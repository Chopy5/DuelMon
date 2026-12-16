package gal.usc.etse.es.servicios.repository;

import gal.usc.etse.es.servicios.model.entity.Friendship;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface FriendshipRepository extends JpaRepository<Friendship, Long> {

  // Encontrar todas las amistades que involucren a un usuario con id -> ordenado por el nombre del
  // amigo
  @EntityGraph(attributePaths = {"trainer1", "trainer2"})
  @Query(
      """
      select f from Friendship f
      where f.trainer1.id = :id or f.trainer2.id = :id
      order by case when f.trainer1.id = :id
                    then f.trainer2.usernameLower
                    else f.trainer1.usernameLower end
      """)
  Page<Friendship> findAllOf(@Param("id") UUID id, Pageable pageable);

  // Encontrar amistad entre a y b
  @Query(
      "select f from Friendship f where (f.trainer1.id = :a and f.trainer2.id = :b) "
          + "or (f.trainer1.id = :b and f.trainer2.id = :a)")
  Optional<Friendship> findBetween(@Param("a") UUID a, @Param("b") UUID b);

  // Para borrar todas las amistades cuando el usuario borra la cuenta
  @Modifying
  @Query("delete from Friendship f where f.trainer1.id = :id or f.trainer2.id = :id")
  void deleteAllOf(@Param("id") UUID id);
}
