package gal.usc.etse.es.servicios.repository;

import gal.usc.etse.es.servicios.model.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    // Buscar un refresh token que no esté revocado, en base al texto del token, y cuyo entrenador no esté borrado -> refresh y logout
    Optional<RefreshToken> findByTokenAndRevokedFalseAndTrainerDeletedAtIsNull(String token);


    // Borrar un token por completo -> al borrar cuenta o cambiar contraseña, invalidan todos los tokens asociados al usuario
    @Modifying
    @Query("DELETE FROM RefreshToken r WHERE r.trainer.id = :trainerId")
    void deleteAllOf(@Param("trainerId") UUID trainerId);

    // Borra todos los refresh tokens ya caducados, lo llama la limpieza programada
    @Modifying
    @Query("DELETE FROM RefreshToken r WHERE r.expiresAt < :now")
    void deleteExpired(@Param("now") Instant now);

    // Borrar un token por id
    @Modifying
    @Query("delete from RefreshToken r where r.token = :token")
    int deleteByToken(@Param("token") String token);
}
