package gal.usc.etse.es.servicios.repository;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface TrainerRepository extends JpaRepository<Trainer, UUID>{

    // findById y findAll vienen ya por defecto

    // Para busquedas internas de la API
    @EntityGraph(attributePaths = "stats")
    Optional<Trainer> findWithStatsByIdAndDeletedAtIsNull(UUID id);


    // Para ver si hay un usuario con el mismo nombre
    boolean existsByUsernameLower(String usernameLower);

    // Buscar por prefijo de nombre
    Page<Trainer> findByUsernameLowerStartingWithAndDeletedAtIsNull(String prefix, Pageable pageable);

    // Para ver si hay un usuario con el mismo email
    boolean existsByMail(String mail);

}
