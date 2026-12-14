package gal.usc.etse.es.servicios.model.entity;

import gal.usc.etse.es.servicios.model.enums.BattleMode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.CreationTimestamp;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "trainers",check = @CheckConstraint(
        name = "trainers_personal_data_check", // Check de que solo tenga los atributos a null si es una cuenta borrada
        constraint = "deleted_at IS NOT NULL OR (username IS NOT NULL AND username_lower IS NOT NULL AND mail IS NOT NULL AND password_hash IS NOT NULL)"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trainer {

    public static final int USERNAME_MAX = 50;
    public static final int EMAIL_MAX = 150;

    // Nombre para usuarios eliminados
    public static final String DELETED_NAME = "Usuario eliminado";

    // Rol fijo usuario para todos
    public static final String ROLE_USER = "USER";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false)
    private String role = ROLE_USER;

    public String getRole() { return role; }

    @Column(nullable = true, length = USERNAME_MAX)
    private @Nullable String username;

    // Distingue usuarios por versión lowercase
    @Column(name = "username_lower", nullable = true, unique = true, length = USERNAME_MAX)
    private @Nullable String usernameLower;

    @Column(nullable = true, unique = true, length = EMAIL_MAX)
    private @Nullable String mail;

    @Column(name = "password_hash", nullable = true, length = 100)
    private @Nullable String passwordHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "avatar_id", nullable = false)
    private Avatar avatar;

    @CreationTimestamp
    @Column(name = "registered_at", nullable = false, updatable = false)
    private Instant registeredAt;

    @Column(name = "deleted_at", nullable = true)
    private @Nullable Instant deletedAt;

    @Column(nullable = false)
    private int coins;

    // Cuando se guarda un entrenador, se guardan tb sus estadísticas -> sino habría que guardarlas por separado
    @OneToMany(mappedBy = "trainer", cascade = CascadeType.PERSIST)
    @MapKey(name = "mode") // Indicamos a Hibernate que la clave es el atributo mode de BattleMode -> sino no sabe donde buscarlo en la BD
    private Map<BattleMode, TrainerStat> stats = new HashMap<>();

    @Version
    private Long version;

    public Trainer(String username, String mail, String passwordHash, Avatar avatar) {
        this.username = username.trim();
        this.usernameLower = username.trim().toLowerCase(Locale.ROOT);
        this.mail = mail.trim().toLowerCase(Locale.ROOT);
        this.passwordHash = passwordHash;
        this.coins = 0;

        // Por cada modo creamos entrada
        for (BattleMode mode : BattleMode.values()) {
            this.stats.put(mode, new TrainerStat(this, mode));
        }

        this.avatar = avatar;

    }

    // Función para borrar los datos personales de un usuario
    public void anonymize() {
        this.deletedAt = Instant.now();
        this.username = null;
        this.usernameLower = null;
        this.mail = null;
        this.passwordHash = null;
    }

    // Función para ver si un usuario ha sido borrado
    public boolean isDeleted() { return deletedAt != null; }

    public void setUsername(String username) {
        this.username = username;
        this.usernameLower = username.toLowerCase(java.util.Locale.ROOT);
    }

    public void setMail(String mail) {
        this.mail = mail;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void setAvatar(Avatar avatar) {
        this.avatar = avatar;
    }


}
