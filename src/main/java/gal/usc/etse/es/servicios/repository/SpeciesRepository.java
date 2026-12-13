package gal.usc.etse.es.servicios.repository;

/*
*   Clase dedicada ao acceso de datos dos pokémon
*   Usaremos unha base de datos para os pokémon (estática, prácticamente solo lectura, pero favorece á velocidade de lecturas)
*
*/

// Usamos un interface que no extienede JpaRepository, porque

import gal.usc.etse.es.servicios.model.entity.Species;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SpeciesRepository extends JpaRepository<Species, String> {

    // Versiones lazy, que traen solo los datos de la propia entidad, pero no su learnset hasta que se pida
    // FindById y findAll vienen ya por defecto


    // Para pokemon concreto completo por id
    @EntityGraph(attributePaths = "learnset")
    Optional<Species> findWithLearnsetById(String id);

    // Para pokemon concreto completo por numero
    @EntityGraph(attributePaths = "learnset")
    Optional<Species> findWithLearnsetByNumber(int number);

    // Search es lazy siempre
    // Que empiece por prefijo y/o que uno de sus tipos sea el pasado
    @Query("""
        SELECT s FROM Species s
        WHERE s.id LIKE CONCAT(:idPrefix, '%')
          AND (:type IS NULL OR :type IN (s.primaryType, s.secondaryType))
        ORDER BY s.name
    """)
    Page<Species> search(@Param("idPrefix") String idPrefix, @Param("type") @Nullable PokemonType type, Pageable pageable);
}
