package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.DuplicateResourceException;
import gal.usc.etse.es.servicios.exceptions.InvalidCredentialsException;
import gal.usc.etse.es.servicios.exceptions.TrainerNotFoundException;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import gal.usc.etse.es.servicios.security.JwtService; // Clase de utilidad JWT (ver nota abajo)
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class TrainerService {

    private final TrainerRepository trainerRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Autowired
    public TrainerService(TrainerRepository trainerRepository,
                          PasswordEncoder passwordEncoder,
                          JwtService jwtService) {
        this.trainerRepository = trainerRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    // Registro (devuelve token directamente para auto-login)
    public AuthResponse register(RegisterRequest request) {
        String username = request.username().trim();
        String mail = request.mail().trim().toLowerCase(Locale.ROOT);

        if (trainerRepository.existsByMail(mail)) {
            throw new DuplicateResourceException("Ese correo ya está registrado");
        }
        if (trainerRepository.existsByUsernameLower(username.toLowerCase(Locale.ROOT))) {
            throw new DuplicateResourceException("Ese nombre de usuario ya existe");
        }

        Trainer trainer = new Trainer(username, mail, passwordEncoder.encode(request.password()));

        try {
            trainerRepository.saveAndFlush(trainer);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateResourceException("El nombre de usuario o el correo ya existen");
        }

        // TODO: Aquí enlazarás la creación de los Pokémon iniciales del entrenador

        String token = jwtService.generateToken(trainer.getId(), trainer.getUsername());
        return AuthResponse.of(token, MyTrainerResponse.from(trainer));
    }

    // Login por email o username
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String cleanId = request.identifier().trim().toLowerCase(Locale.ROOT);

        Optional<Trainer> trainerOpt = cleanId.contains("@")
                ? trainerRepository.findWithStatsByMailAndDeletedAtIsNull(cleanId)
                : trainerRepository.findWithStatsByUsernameLowerAndDeletedAtIsNull(cleanId);

        Trainer trainer = trainerOpt
                .orElseThrow(() -> new InvalidCredentialsException("Credenciales incorrectas"));

        if (!passwordEncoder.matches(request.password(), trainer.getPasswordHash())) {
            throw new InvalidCredentialsException("Credenciales incorrectas");
        }

        String token = jwtService.generateToken(trainer.getId(), trainer.getUsername());
        return AuthResponse.of(token, MyTrainerResponse.from(trainer));
    }

    // Perfil privado (/me)
    @Transactional(readOnly = true)
    public MyTrainerResponse getMyProfile(UUID trainerId) {
        Trainer trainer = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(trainerId)
                .orElseThrow(() -> new TrainerNotFoundException("Entrenador no encontrado"));
        return MyTrainerResponse.from(trainer);
    }

    // Actualización parcial (PATCH /me)
    public MyTrainerResponse updateProfile(UUID trainerId, UpdateTrainerRequest request) {
        Trainer trainer = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(trainerId)
                .orElseThrow(() -> new TrainerNotFoundException("Entrenador no encontrado"));

        if (request.username() != null && !request.username().isBlank()) {
            String newUsername = request.username().trim();
            String newLower = newUsername.toLowerCase(Locale.ROOT);
            if (!newLower.equals(trainer.getUsername().toLowerCase(Locale.ROOT))
                    && trainerRepository.existsByUsernameLower(newLower)) {
                throw new DuplicateResourceException("Ese nombre de usuario ya está en uso");
            }
            trainer.setUsername(newUsername);
        }

        if (request.mail() != null && !request.mail().isBlank()) {
            verifyCurrentPassword(request.currentPassword(), trainer);
            String newMail = request.mail().trim().toLowerCase(Locale.ROOT);
            if (!newMail.equals(trainer.getMail()) && trainerRepository.existsByMail(newMail)) {
                throw new DuplicateResourceException("Ese correo ya está en uso");
            }
            trainer.setMail(newMail);
        }

        if (request.newPassword() != null && !request.newPassword().isBlank()) {
            verifyCurrentPassword(request.currentPassword(), trainer);
            trainer.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        }

        return MyTrainerResponse.from(trainer);
    }

    // Perfil público por UUID
    @Transactional(readOnly = true)
    public PublicTrainerResponse getTrainerById(UUID id) {
        return trainerRepository.findWithStatsByIdAndDeletedAtIsNull(id)
                .map(PublicTrainerResponse::from)
                .orElseThrow(() -> new TrainerNotFoundException("Entrenador no encontrado con id: " + id));
    }

    // Búsqueda por prefijo
    @Transactional(readOnly = true)
    public PageResponse<TrainerSummary> searchTrainers(String query, Pageable pageable) {
        String prefix = query.trim().toLowerCase(Locale.ROOT);
        Page<Trainer> page = trainerRepository.findByUsernameLowerStartingWithAndDeletedAtIsNull(prefix, pageable);
        return PageResponse.of(page, TrainerSummary::from);
    }

    // Baja de cuenta propia (anonimiza)
    public void deleteTrainer(UUID trainerId, DeleteAccountRequest request) {
        Trainer trainer = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(trainerId)
                .orElseThrow(() -> new TrainerNotFoundException("Entrenador no encontrado"));

        verifyCurrentPassword(request.password(), trainer);
        trainer.anonymize();
    }

    private void verifyCurrentPassword(String rawPassword, Trainer trainer) {
        if (rawPassword == null || !passwordEncoder.matches(rawPassword, trainer.getPasswordHash())) {
            throw new InvalidCredentialsException("Contraseña actual incorrecta");
        }
    }
}