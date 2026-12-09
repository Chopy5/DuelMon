package gal.usc.etse.es.servicios.model.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refresh_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {


    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    // El UUID guardado como token -> length 36 porque es lo que mide un UUID
    // Opaco y de larga duración -> NO es un JWT, es un UUID aleatorio
    @Column(nullable = false, unique = true, updatable = false, length = 36)
    private String token;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer_id")
    private Trainer trainer;

    @Column(nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private boolean revoked = false;

    public RefreshToken(String token, Trainer trainer, Instant expiresAt) {
        this.token = token;
        this.trainer = trainer;
        this.expiresAt = expiresAt;
    }

    public boolean isExpired() { return expiresAt.isBefore(Instant.now()); }

    public void revoke() { this.revoked = true; }

}
