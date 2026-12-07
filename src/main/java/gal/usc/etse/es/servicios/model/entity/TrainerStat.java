package gal.usc.etse.es.servicios.model.entity;


import gal.usc.etse.es.servicios.model.enums.BattleMode;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;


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

    public TrainerStat(Trainer trainer, BattleMode mode) {
        this.trainer = trainer;
        this.mode = mode;
        this.wins = 0;
        this.losses = 0;
    }

    public void recordWin(int eloGained) {
        this.wins++;
        this.elo += eloGained;
    }

    public void recordLoss(int eloLost) {
        this.losses++;
        // Asegura que nunca baja de 0 el ELO
        this.elo = Math.max(0, this.elo - eloLost);
    }

}
