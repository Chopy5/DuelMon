package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.*;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.entity.TrainerStat;
import gal.usc.etse.es.servicios.repository.RefreshTokenRepository;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class TrainerService {

    private final TrainerRepository trainerRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AvatarService avatarService;
    private final String baseAvatarUrl;

    private final FriendService friendService;
    private final TeamBuilderService teamBuilderService;   // removeAllOf: borra los equipos al dar de baja
    private final MatchingService matchingService;         // cancelAllOf: cancela las invitaciones en memoria
    private final BattleService battleService;             // hasActiveBattle: impide borrar la cuenta con un combate en curso

    // Tamaño fijo de pagina de usuarios
    private static final int USERS_SEARCH_PAGE_SIZE = 20;

    @Autowired
    public TrainerService(TrainerRepository trainerRepository,
                          PasswordEncoder passwordEncoder,
                          RefreshTokenRepository refreshTokenRepository, AvatarService avatarService,
                          @Value("${duelmon.app.base-url}${duelmon.avatars.base-url}") String baseAvatarUrl,
                          FriendService friendService,
                          TeamBuilderService teamBuilderService,
                          MatchingService matchingService,
                          BattleService battleService) {
        this.trainerRepository = trainerRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenRepository = refreshTokenRepository;
        this.avatarService = avatarService;
        this.baseAvatarUrl = baseAvatarUrl;
        this.friendService = friendService;
        this.teamBuilderService = teamBuilderService;
        this.matchingService = matchingService;
        this.battleService = battleService;
    }

    // Obtener datos completos de MI entrenador
    @Transactional(readOnly = true)
    public MyTrainerResponse getMyProfile(UUID trainerId) {
        Trainer trainer = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(trainerId)
                .orElseThrow(() -> new TrainerNotFoundException(trainerId));
        return MyTrainerResponse.from(trainer, baseAvatarUrl);
    }

    // Actualización de MI perfil (PATCH) -> solo puede cambiar de nombre, correo, contraseña y avatar
    // Si hay choque entre versiones reintentos
    @Retryable(
            maxRetries = 3,
            delay = 100,
            multiplier = 2.0,
            maxDelay = 500,
            jitter = 20,
            includes = ObjectOptimisticLockingFailureException.class
    )
    public MyTrainerResponse updateProfile(UUID trainerId, UpdateTrainerRequest request) {

        // Obtenemos el entrenador
        Trainer trainer = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(trainerId)
                .orElseThrow(() -> new TrainerNotFoundException(trainerId));


        // Como son opcionales, hay que comprobar cada uno
        if (request.username() != null) {

            // Guarda nombre de usuario siempre que no lo está usando otro
            String newUsername = request.username().trim();
            String newLower = newUsername.toLowerCase(Locale.ROOT);

            // Compara lowercase
            if (!newLower.equals(trainer.getUsername().toLowerCase(Locale.ROOT))
                    && trainerRepository.existsByUsernameLower(newLower)) {
                throw new DuplicateResourceException("Ese nombre de usuario ya está en uso");
            }

            // Guarda la versión normal, no lowercase
            trainer.setUsername(newUsername);
        }

        // Lo mismo con el correo
        if (request.mail() != null) {

            verifyCurrentPassword(request.currentPassword(), trainer);
            String newMail = request.mail().trim().toLowerCase(Locale.ROOT);
            if (!newMail.equals(trainer.getMail()) && trainerRepository.existsByMail(newMail)) {
                throw new DuplicateResourceException("Ese correo ya está en uso");
            }
            trainer.setMail(newMail);
        }

        // Lo mismo con la contraseña
        if (request.newPassword() != null) {

            // No probamos isBlank() porque ya ly hace el DTO

            // Recortamos para que se ajuste a los 72 bytes de BCrypt
            if (request.newPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new InvalidInputException("La contraseña es demasiado larga");
            }

            // Verifia que pasó su contraseña anterior
            verifyCurrentPassword(request.currentPassword(), trainer);

            // Cambia a la nueva contraseña
            trainer.setPasswordHash(passwordEncoder.encode(request.newPassword()));
            refreshTokenRepository.deleteAllOf(trainerId);  // Reiniciamos tokens refreh tras cambiar contraseña, por si cambiaba porque le han robado
        }

        // Lo mismo con el avatar
        if (request.avatar() != null) {
            trainer.setAvatar(avatarService.findById(request.avatar()));
        }

        return MyTrainerResponse.from(trainer, baseAvatarUrl);
    }

    // Perfil público por UUID
    @Transactional(readOnly = true)
    public PublicTrainerResponse getTrainerById(UUID id) {
        return trainerRepository.findWithStatsByIdAndDeletedAtIsNull(id)
                .map(t -> PublicTrainerResponse.from(t, baseAvatarUrl))
                .orElseThrow(() -> new TrainerNotFoundException(id));
    }

    // Resumen de un entrenador por su nombre exacto (sin distinguir mayúsculas)
    @Transactional(readOnly = true)
    public TrainerSummary getSummaryByUsername(String username) {
        String lower = username.trim().toLowerCase(Locale.ROOT);
        return trainerRepository.findByUsernameLowerAndDeletedAtIsNull(lower)
                .map(t -> TrainerSummary.from(t, baseAvatarUrl))
                .orElseThrow(() -> new TrainerNotFoundException(username));
    }

    // Búsqueda por prefijo
    @Transactional(readOnly = true)
    public List<TrainerSummary> searchTrainers(String query) {
        String prefix = query.trim().toLowerCase(Locale.ROOT);

        // Devolvemos solo los 20 primeros, para no revelar mucho
        List<Trainer> trainers = trainerRepository.findTop20ByUsernameLowerStartingWithAndDeletedAtIsNullOrderByUsernameLower(prefix);

        return trainers.stream().map(t -> TrainerSummary.from(t, baseAvatarUrl)).toList();
    }

    // Borrado de MI cuenta (anonimiza: conserva los combates y las repeticiones)
    public void deleteTrainer(UUID trainerId, DeleteAccountRequest request) {
        Trainer trainer = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(trainerId)
                .orElseThrow(() -> new TrainerNotFoundException(trainerId));

        // Comprueba contraseña antes de anonimizar
        verifyCurrentPassword(request.password(), trainer);

        // Si tiene un combate en curso, tiene que rendirse (es mas facil asi para nosotros)
        if (battleService.hasActiveBattle(trainerId)) {
            throw new BattleConflictException("Tienes un combate en curso: ríndete antes de borrar la cuenta");
        }

        friendService.removeAllOf(trainerId);
        teamBuilderService.removeAllOf(trainerId);
        trainer.anonymize();
        refreshTokenRepository.deleteAllOf(trainerId); // Borrar tokens al borrar la cuenta

        // Cancelamos invitaciones
        matchingService.cancelAllOf(trainerId);
    }

    // Para verificar la contraseña si se pide una confirmación de una operación delicada -> WrongPasswordExcepcion
    // En el login no se usa esta excepcion -> sino exponemos quien tiene cuenta y quien no
    private void verifyCurrentPassword(String rawPassword, Trainer trainer) {
        if (rawPassword == null || !passwordEncoder.matches(rawPassword, trainer.getPasswordHash())) {
            throw new WrongPasswordException("Contraseña incorrecta introducida");
        }
    }


    // Actualizar estadisticas con el evento de combate terminado
    public void registerResult(BattleFinishedEvent event) {

        UUID winnerId = event.winnerId();
        if (winnerId == null) return;                     // empate no cuenta
        UUID loserId = winnerId.equals(event.player1()) ? event.player2() : event.player1();

        // Busca a los entrenadores
        Optional<Trainer> ganadorOpt = trainerRepository.findById(winnerId);
        Optional<Trainer> perdedorOpt = trainerRepository.findById(loserId);

        if (ganadorOpt.isEmpty() || perdedorOpt.isEmpty()) return;

        Trainer ganador = ganadorOpt.get();
        Trainer perdedor = perdedorOpt.get();

        // Obtiene stats
        TrainerStat winnerStat = ganador.getStats().get(event.mode());
        TrainerStat loserStat = perdedor.getStats().get(event.mode());

        if (winnerStat == null || loserStat == null) return;

        // Obtiene los ELOs
        int winnerElo = winnerStat.getElo();
        int loserElo = loserStat.getElo();

        // Si no se borró ninguno
        if (!ganador.isDeleted()) winnerStat.recordWin(loserElo);
        if (!perdedor.isDeleted()) loserStat.recordLoss(winnerElo);
    }


}