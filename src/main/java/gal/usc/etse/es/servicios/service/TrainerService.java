package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.DuplicateResourceException;
import gal.usc.etse.es.servicios.exceptions.InvalidCredentialsException;
import gal.usc.etse.es.servicios.exceptions.TrainerNotFoundException;
import gal.usc.etse.es.servicios.model.dto.*;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import gal.usc.etse.es.servicios.utils.FormatUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
@Transactional
public class TrainerService {

    private final TrainerRepository trainerRepository;
    private final PasswordEncoder passwordEncoder;

    @Autowired
    public TrainerService(TrainerRepository trainerRepository, PasswordEncoder passwordEncoder) {
        this.trainerRepository = trainerRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // Registrar entrenador
    @Transactional()
    public MyTrainerResponse register(RegisterRequest request) {

        // El DTO ya viene limpio
        String username = request.username();
        String mail = request.mail();


        if (trainerRepository.existsByMail(mail)) {
            throw new DuplicateResourceException("Ese correo ya está registrado");
        }

        if (trainerRepository.existsByUsernameLower(username.toLowerCase(Locale.ROOT))) {
            throw new DuplicateResourceException("Ese nombre de usuario ya existe");
        }

        Trainer trainer = new Trainer(username,mail,passwordEncoder.encode(request.password()));

        // Nos aseguramos que no hay condición de carrera
        try {
            trainerRepository.saveAndFlush(trainer);    // COMO USAMOS UUID, save no envía el INSERT hasta que se hace commit, así que le obligamos con FLUSH, para poder capturar fallos
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateResourceException("El nombre de usuario o el correo ya existen");
        }

        return MyTrainerResponse.from(trainer);
    }

    // Obtener información completa pública
    public PublicTrainerResponse getTrainerById(UUID id) {
        return trainerRepository.findWithStatsByIdAndDeletedAtIsNull(id).map(PublicTrainerResponse::from).orElseThrow(() -> new TrainerNotFoundException("Entrenador no encontrado con id: " + id));
    }

    // Búsqueda por nombre, con información resumida
    public PageResponse<TrainerSummary> searchTrainers(String query, Pageable pageable) {
        String prefix = query.trim().toLowerCase(Locale.ROOT);
        Page<Trainer> page = trainerRepository.findByUsernameLowerStartingWithAndDeletedAtIsNull(prefix,pageable);

        return PageResponse.of(page,TrainerSummary::from);
    }


    // Borrado de cuenta
    @Transactional
    public void deleteTrainer(UUID id, DeleteAccountRequest request) {

        Trainer trainer = trainerRepository.findWithStatsByIdAndDeletedAtIsNull(id).orElseThrow(() -> new TrainerNotFoundException("Entrenador no encontrado con id: " + id));

        if (!passwordEncoder.matches(request.password(), trainer.getPasswordHash())) {
            throw new InvalidCredentialsException("Contraseña incorrecta");
        }

        trainer.anonymize();
    }






    /* Debería ter algo que ver coa autenticación? coas amistades? SI */



}
