package gal.usc.etse.es.servicios.repository;

import gal.usc.etse.es.servicios.model.entity.Friendship;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {

    // Encontrar todas las amistades que involucren a un usuario con id
    @EntityGraph(attributePaths = {"trainer1", "trainer2"})
    @Query("select f from Friendship f where f.trainer1.id = :id or f.trainer2.id = :id")
    List<Friendship> findAllOf(@Param("id") UUID id);

    // Encontrar amistad entre a y b
    @Query("select f from Friendship f where (f.trainer1.id = :a and f.trainer2.id = :b) " +
            "or (f.trainer1.id = :b and f.trainer2.id = :a)")
    Optional<Friendship> findBetween(@Param("a") UUID a, @Param("b") UUID b);

    // Para borrar todas las amistades cuando el usuario borra la cuenta
    @Modifying
    @Query("delete from Friendship f where f.trainer1.id = :id or f.trainer2.id = :id")
    void deleteAllOf(@Param("id") UUID id);
}
