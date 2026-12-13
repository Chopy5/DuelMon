package gal.usc.etse.es.servicios.repository;


import gal.usc.etse.es.servicios.model.entity.Move;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;


@Repository
public interface MoveRepository extends JpaRepository<Move, String> {

    // Que empiece por prefijo y/o sea del tipo y/o sea de la categoría
    @Query("""
        SELECT m FROM Move m
        WHERE m.id LIKE CONCAT(:idPrefix, '%')
          AND (:type IS NULL OR m.type = :type)
          AND (:category IS NULL OR m.category = :category)
        ORDER BY m.id
        """)
    Page<Move> search(@Param("idPrefix") String idPrefix,
                      @Nullable @Param("type") PokemonType type,
                      @Nullable @Param("category") MoveClass category,
                      Pageable pageable);
}
