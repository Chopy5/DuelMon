package gal.usc.etse.es.servicios.repository;

import gal.usc.etse.es.servicios.model.entity.Trainer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TrainerRepository extends JpaRepository<Trainer, UUID> {


    // Obtener datos completos de un entrenador
    @EntityGraph(attributePaths = "stats")
    Optional<Trainer> findWithStatsByIdAndDeletedAtIsNull(UUID id);

    @EntityGraph(attributePaths = "stats")
    Optional<Trainer> findWithStatsByUsernameLowerAndDeletedAtIsNull(String usernameLower);

    // Encuentra entrenador, pero sin sus datos completos de estadisticas -> para amistades
    Optional<Trainer> findByIdAndDeletedAtIsNull(UUID id);

    // Buscar entrenadores con filtros
    List<Trainer> findTop20ByUsernameLowerStartingWithAndDeletedAtIsNullOrderByUsernameLower(String prefix);

    // Para obtener el entrenador para el login
    Optional<Trainer> findByMailAndDeletedAtIsNull(String mail); // Correo
    Optional<Trainer> findByUsernameLowerAndDeletedAtIsNull(String usernameLower); // Usuario

    // Para comprobar si existe el usurio con el id
    boolean existsByIdAndDeletedAtIsNull(UUID id);

    // Para comprobar si ya existe el usuario
    boolean existsByUsernameLower(String usernameLower);
    boolean existsByMail(String mail);
}
