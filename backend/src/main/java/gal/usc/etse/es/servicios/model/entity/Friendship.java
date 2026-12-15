package gal.usc.etse.es.servicios.model.entity;

import gal.usc.etse.es.servicios.model.enums.BattleMode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "friendships", uniqueConstraints = {
        // Aseguramos que no es uno con el mismo
        @UniqueConstraint(columnNames = {"trainer1_id", "trainer2_id"})},
        // Aseguramos que están siempre en el mismo orden, para no duplicar
        check = @CheckConstraint(constraint = "trainer1_id < trainer2_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Friendship {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer1_id")
    private Trainer trainer1;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer2_id")
    private Trainer trainer2;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    // H2H modo random
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "trainer1Wins", column = @Column(name = "random_user1_wins")),
            @AttributeOverride(name = "trainer2Wins", column = @Column(name = "random_user2_wins"))
    })
    private HeadToHead randomH2H = new HeadToHead();

    // H2H modo teams
    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "trainer1Wins", column = @Column(name = "teams_user1_wins")),
            @AttributeOverride(name = "trainer2Wins", column = @Column(name = "teams_user2_wins"))
    })
    private HeadToHead teamsH2H = new HeadToHead();

    @Version
    private Long version;

    public Friendship(Trainer a, Trainer b) {

        // Que no sean nulos
        if (a == null || b == null) {
            throw new IllegalArgumentException("Los usuarios no pueden ser nulos");
        }

        // Que no sean iguales
        if (a.getId().equals(b.getId())) {
            throw new IllegalArgumentException("Un usuario no puede ser amigo de sí mismo");
        }

        // Garantiza que trainer1 siempre sea el de menor ID
        if (idPrecedes(a,b)) {
            this.trainer1 = a;
            this.trainer2 = b;
        } else {
            this.trainer1 = b;
            this.trainer2 = a;
        }
        this.createdAt = Instant.now();
    }

    // Constructor adicional que acepta una FriendRequest como entrada directa
    public Friendship(FriendRequest request) {
        this(request.getSender(), request.getReceiver());
    }

    // Funcion para registrar una victoria en el H2H correspondiente según el modo
    public void recordWin(UUID winnerId, BattleMode mode) {
        boolean trainer1Won;

        // Asegura que son los de la amistad
        if (winnerId.equals(trainer1.getId())) {
            trainer1Won = true;
        } else if (winnerId.equals(trainer2.getId())) {
            trainer1Won = false;
        } else {
            throw new IllegalArgumentException("El ganador no pertenece a esta amistad");
        }

        // Asegura que es un modo de juego válido
        if (mode == BattleMode.RANDOM) {
            randomH2H.addWin(trainer1Won);
        } else if (mode == BattleMode.USER_TEAMS) {
            teamsH2H.addWin(trainer1Won);
        } else {
            throw new IllegalArgumentException("El modo seleccionado no existe o no tiene H2H");
        }
    }


    // Para comparar los UUIDs y saber cual es menor
    private static boolean idPrecedes(Trainer a, Trainer b) {
        return a.getId().toString().compareTo(b.getId().toString()) < 0;
    }

}
