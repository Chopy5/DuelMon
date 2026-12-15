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
import java.util.Locale;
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
    private final BattleService battleService;             // forfeitAllOf: rinde los combates en curso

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
            if (request.newPassword().isBlank()) {
                throw new InvalidInputException("La nueva contraseña no puede estar en blanco");   // 400
            }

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
    public PageResponse<TrainerSummary> searchTrainers(String query) {
        String prefix = query.trim().toLowerCase(Locale.ROOT);

        // Devolvemos siempre la página 0 con un límite de 20 elementos y ordenado por nombre
        Pageable pageable = PageRequest.of(0, USERS_SEARCH_PAGE_SIZE, Sort.by("usernameLower"));

        Page<Trainer> page = trainerRepository.findByUsernameLowerStartingWithAndDeletedAtIsNull(prefix, pageable);
        return PageResponse.of(page, t -> TrainerSummary.from(t, baseAvatarUrl));
    }

    // Borrado de MI cuenta (anonimiza realmente, para que sigan los datos para las repeticiones) EN ALGUN MOMENTO TENDREMOS QUE BORRARLO NO???
    public void deleteTrainer(UUID trainerId, DeleteAccountRequest request) {
        Trainer trainer = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(trainerId)
                .orElseThrow(() -> new TrainerNotFoundException(trainerId));

        // Comprueba contraseña antes de anonimizar
        verifyCurrentPassword(request.password(), trainer);

        // Cancelamos invitaciones
        matchingService.cancelAllOf(trainerId);

        // Si tiene un combate en curso, tiene que rendirse (es mas facil asi para nosotros)
        if (battleService.hasActiveBattle(trainerId)) {
            throw new BattleConflictException("Tienes un combate en curso: ríndete antes de borrar la cuenta");
        }

        friendService.removeAllOf(trainerId);
        teamBuilderService.removeAllOf(trainerId);
        trainer.anonymize();
        refreshTokenRepository.deleteAllOf(trainerId); // Borrar tokens al borrar la cuenta
    }

    // Para verificar la contraseña si se pide una confirmación de una operación delicada -> WrongPasswordExcepcion
    // En el login no se usa esta excepcion -> sino exponemos quien tiene cuenta y quien no
    private void verifyCurrentPassword(String rawPassword, Trainer trainer) {
        if (rawPassword == null || !passwordEncoder.matches(rawPassword, trainer.getPasswordHash())) {
            throw new WrongPasswordException("Contraseña incorrecta introducida");
        }
    }

    /*

    @EventListener
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void onBattleFinished(BattleFinishedEvent event) {
        UUID winnerId = event.winnerId();
        if (winnerId == null) return;                    // empate: no cuenta
        UUID loserId = winnerId.equals(event.player1()) ? event.player2() : event.player1();
        try {
            transactionTemplate.executeWithoutResult(status -> {
                TrainerStat w = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(winnerId)
                        .orElseThrow().getStats().get(event.mode());
                TrainerStat l = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(loserId)
                        .orElseThrow().getStats().get(event.mode());
                double expectedWin = 1.0 / (1 + Math.pow(10, (l.getElo() - w.getElo()) / 400.0));
                int delta = (int) Math.round(32 * (1 - expectedWin));
                w.recordWin(delta);
                l.recordLoss(delta);
            });
        } catch (RuntimeException e) {
            log.warn("No se pudieron actualizar las estadísticas del combate {}", event.battleId(), e);
        }
    }

     */

}