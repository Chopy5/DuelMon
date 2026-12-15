package gal.usc.etse.es.servicios.repository;

import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PokemonTeamRepository extends JpaRepository<PokemonTeam, UUID> {

    List<PokemonTeam> findAllByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    Optional<PokemonTeam> findByIdAndOwnerId(UUID id, UUID ownerId);

    void deleteAllByOwnerId(UUID ownerId);

    long countByOwnerId(UUID ownerId);
}
