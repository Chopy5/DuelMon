package gal.usc.etse.es.servicios.repository;

import gal.usc.etse.es.servicios.model.entity.FriendRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FriendRequestRepository extends JpaRepository<FriendRequest, UUID> {

    // Cuenta numero de solicitudes enviadas por él pendientes
    long countBySenderIdAndExpiresAtAfter(UUID senderId, Instant now);

    // Buscar todas las recibidas (IN) ordenadas de nuevas a viejas
    @EntityGraph(attributePaths = {"sender", "receiver"})
    Page<FriendRequest> findByReceiverIdAndExpiresAtAfterOrderByCreatedAtDesc(UUID receiverId, Instant now, Pageable pageable);

    // Buscar todas las enviadas (OUT) ordenadas de nuevas a viejas
    @EntityGraph(attributePaths = {"sender", "receiver"})
    Page<FriendRequest> findBySenderIdAndExpiresAtAfterOrderByCreatedAtDesc(UUID senderId, Instant now, Pageable pageable);

    // Con emisor y receptor ya cargados (son LAZY en la entidad)
    @EntityGraph(attributePaths = {"sender", "receiver"})
    Optional<FriendRequest> findWithTrainersById(UUID id);

    // Solicitudes recibidas / enviadas que todavía no han caducado (createdAt > cutoff), las más recientes primero
    @EntityGraph(attributePaths = {"sender", "receiver"})
    List<FriendRequest> findByReceiverIdAndCreatedAtAfterOrderByCreatedAtDesc(UUID receiverId, Instant cutoff);

    @EntityGraph(attributePaths = {"sender", "receiver"})
    List<FriendRequest> findBySenderIdAndCreatedAtAfterOrderByCreatedAtDesc(UUID senderId, Instant cutoff);

    boolean existsBySenderIdAndReceiverId(UUID senderId, UUID receiverId);

    // Borra las caducadas (si no, la restricción única emisor+receptor impediría volver a enviar)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from FriendRequest r where r.createdAt < :cutoff")
    int deleteExpired(@Param("cutoff") Instant cutoff);

    // Borra todas las solicitudes caducadas entre 2 personas concretas
    @Modifying
    @Query("delete from FriendRequest r where r.expiresAt < :now and " +
            "((r.sender.id = :a and r.receiver.id = :b) or (r.sender.id = :b and r.receiver.id = :a))")
    void deleteExpiredBetween(@Param("a") UUID a, @Param("b") UUID b, @Param("now") Instant now);

    // Borrar todas las solicitudes de uno -> para cuando borra la cuenta
    @Modifying
    @Query("delete from FriendRequest r where r.sender.id = :id or r.receiver.id = :id")
    void deleteAllOf(@Param("id") UUID id);

    // Borrar todas las solicitudes caducadas
    @Modifying
    @Query("delete from FriendRequest r where r.expiresAt < :now")
    int deleteAllExpired(@Param("now") Instant now);
}
