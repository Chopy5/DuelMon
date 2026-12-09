package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.DuplicateResourceException;
import gal.usc.etse.es.servicios.exceptions.InvalidCredentialsException;
import gal.usc.etse.es.servicios.exceptions.TrainerNotFoundException;
import gal.usc.etse.es.servicios.exceptions.WrongPasswordException;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.repository.RefreshTokenRepository;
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
    private final RefreshTokenRepository refreshTokenRepository;

    @Autowired
    public TrainerService(TrainerRepository trainerRepository,
                          PasswordEncoder passwordEncoder,
                          RefreshTokenRepository refreshTokenRepository) {
        this.trainerRepository = trainerRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenRepository = refreshTokenRepository;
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
            refreshTokenRepository.deleteAllOf(trainerId);  // Reiniciamos tokens tras cambiar contraseña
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
        refreshTokenRepository.deleteAllOf(trainerId); // Borrar tokens al borrar la cuenta
    }

    // Para verificar la contraseña si se pide una confirmación de una operación delicada -> WrongPasswordExcepcion
    // En el login no se usa esta excepcion -> sino exponemos quien tiene cuenta y quien no
    private void verifyCurrentPassword(String rawPassword, Trainer trainer) {
        if (rawPassword == null || !passwordEncoder.matches(rawPassword, trainer.getPasswordHash())) {
            throw new WrongPasswordException("Contraseña incorrecta introducida");
        }
    }
}