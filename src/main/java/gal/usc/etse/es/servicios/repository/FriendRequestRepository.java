package gal.usc.etse.es.servicios.repository;

import gal.usc.etse.es.servicios.model.entity.FriendRequest;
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
public interface FriendRequestRepository extends JpaRepository<FriendRequest, Long> {

    // Con emisor y receptor ya cargados (son LAZY en la entidad)
    @EntityGraph(attributePaths = {"sender", "receiver"})
    Optional<FriendRequest> findWithTrainersById(Long id);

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
}
