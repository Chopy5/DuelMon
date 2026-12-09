package gal.usc.etse.es.servicios.model.entity;

import gal.usc.etse.es.servicios.model.enums.BattleMode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "trainers")
@Getter
// SIN SETTERS
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trainer {

    public static final int USERNAME_MAX = 50;
    public static final int EMAIL_MAX = 150;

    // Rol fijo usuario para todos
    public static final String ROLE_USER = "USER";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false)
    private String role = ROLE_USER;

    public String getRole() { return role; }

    @Column(nullable = false, length = USERNAME_MAX)
    private String username;

    // Distingue usuarios por versión lowercase
    @Column(name = "username_lower", nullable = false, unique = true, length = USERNAME_MAX)
    private String usernameLower;

    @Column(nullable = false, unique = true, length = EMAIL_MAX)
    private String mail;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @CreationTimestamp
    @Column(name = "registered_at", nullable = false, updatable = false)
    private Instant registeredAt;

    @Column(name = "deleted_at", nullable = true)
    private Instant deletedAt;

    @Column(nullable = false)
    private int coins;

    // Cuando se guarda un entrenador, se guardan tb sus estadísticas -> sino habría que guardarlas por separado
    @OneToMany(mappedBy = "trainer", cascade = CascadeType.PERSIST)
    @MapKey(name = "mode") // Indicamos a Hibernate que la clave es el atributo mode de BattleMode -> sino no sabe donde buscarlo en la BD
    private Map<BattleMode, TrainerStat> stats = new HashMap<>();

    public Trainer(String username, String mail, String passwordHash) {
        this.username = username.trim();
        this.usernameLower = username.trim().toLowerCase(Locale.ROOT);
        this.mail = mail.trim().toLowerCase(Locale.ROOT);
        this.passwordHash = passwordHash;
        this.coins = 0;

        // Por cada modo creamos entrada
        for (BattleMode mode : BattleMode.values()) {
            this.stats.put(mode, new TrainerStat(this, mode));
        }

    }

    // Función para borrar los datos personales de un usuario
    public void anonymize() {
        this.deletedAt = Instant.now();
        this.username = "deleted-" + id; // Guarda el nombre con el id
        this.usernameLower = this.username;     // libera el nombre original
        this.mail = id + "@deleted.invalid";   // libera el correo
        this.passwordHash = "!";                // ningún login puede coincidir con esto
    }

    // Función para ver si un usuario ha sido borrado
    public boolean isDeleted() { return deletedAt != null; }

    public void setUsername(String username) {
        this.username = username;
        this.usernameLower = username.toLowerCase(java.util.Locale.ROOT);
    }

    // Dentro de Trainer.java
    public void changeUsername(String newUsername) {
        this.username = newUsername;
        this.usernameLower = newUsername.toLowerCase(java.util.Locale.ROOT);
    }

    public void changeMail(String newMail) {
        this.mail = newMail;
    }

    public void changePasswordHash(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
    }

    public void setMail(String mail) {
        this.mail = mail;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

}
