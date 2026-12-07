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
public interface TrainerRepository extends JpaRepository<Trainer, UUID> {

    @EntityGraph(attributePaths = "stats")
    Optional<Trainer> findWithStatsByIdAndDeletedAtIsNull(UUID id);

    @EntityGraph(attributePaths = "stats")
    Optional<Trainer> findWithStatsByMailAndDeletedAtIsNull(String mail);

    @EntityGraph(attributePaths = "stats")
    Optional<Trainer> findWithStatsByUsernameLowerAndDeletedAtIsNull(String usernameLower);

    boolean existsByUsernameLower(String usernameLower);

    boolean existsByMail(String mail);

    Page<Trainer> findByUsernameLowerStartingWithAndDeletedAtIsNull(String prefix, Pageable pageable);
}
