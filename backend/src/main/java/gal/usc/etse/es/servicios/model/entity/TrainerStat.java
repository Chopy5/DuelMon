package gal.usc.etse.es.servicios.model.entity;


import gal.usc.etse.es.servicios.model.enums.BattleMode;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;


@Entity
@Table(name = "trainer_stats", uniqueConstraints = {
        // Evita que un usuario tenga dos registros para el mismo modo de juego
        @UniqueConstraint(columnNames = {"trainer_id", "battle_mode"})},
        // Comprueba que sean >= 0 siempre
        check = @CheckConstraint(constraint = "wins >= 0 AND losses >= 0 AND elo >= 0"))


@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TrainerStat {

    public static final int INITIAL_ELO = 1200;
    private static final int K_FACTOR = 32;

    // Aqui no usamos UUID, no va a haber endpoint, es clase interna para el servidor
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "battle_mode", nullable = false)
    private BattleMode mode;

    @Column(nullable = false)
    private int wins;

    @Column(nullable = false)
    private int losses;

    @Column(nullable = false)
    private int elo = INITIAL_ELO;

    // Relación obligatoria
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trainer_id", nullable = false)
    private Trainer trainer;

    @Version
    private Long version;

    public TrainerStat(Trainer trainer, BattleMode mode) {
        this.trainer = trainer;
        this.mode = mode;
        this.wins = 0;
        this.losses = 0;
    }

    public void recordWin(int opponentElo) {
        this.wins++;
        this.elo += eloChange(this.elo, opponentElo, 1.0);
    }

    public void recordLoss(int opponentElo) {
        this.losses++;
        // Nunca baja de 0 (lo exige el check de la tabla)
        this.elo = Math.max(0, this.elo + eloChange(this.elo, opponentElo, 0.0));
    }

    // Calcula la variación de ELO ne funcion de los ELOs de los participanetes y el resultado
    private static int eloChange(int myElo, int opponentElo, double resultado) {
        double esperado = 1.0 / (1 + Math.pow(10, (opponentElo - myElo) / 400.0));
        return (int) Math.round(K_FACTOR * (resultado - esperado));
    }

}
