package gal.usc.etse.es.servicios.model.entity;

import gal.usc.etse.es.servicios.model.entity.TrainerStat;
import gal.usc.etse.es.servicios.model.enums.BattleMode;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

// Tests unitarios (sin Spring ni BD) del cálculo de ELO (K = 32) que vive dentro de TrainerStat.
// Fórmula: esperado = 1 / (1 + 10^((eloRival - miElo) / 400)); cambio = round(32 * (resultado - esperado))
class TrainerStatTest {

    private static TrainerStat statWithElo(int elo) {
        TrainerStat stat = new TrainerStat(null, BattleMode.USER_TEAMS);
        ReflectionTestUtils.setField(stat, "elo", elo);
        return stat;
    }

    @Test
    void newStat_startsAtInitialEloWithNoWinsOrLosses() {
        TrainerStat stat = new TrainerStat(null, BattleMode.RANDOM);

        assertThat(stat.getElo()).isEqualTo(TrainerStat.INITIAL_ELO).isEqualTo(1200);
        assertThat(stat.getWins()).isZero();
        assertThat(stat.getLosses()).isZero();
        assertThat(stat.getMode()).isEqualTo(BattleMode.RANDOM);
    }

    @Test
    void win_againstEqualOpponent_gainsHalfOfK() {
        TrainerStat stat = statWithElo(1200);

        stat.recordWin(1200);

        assertThat(stat.getElo()).isEqualTo(1216);   // 32 * (1 - 0.5)
        assertThat(stat.getWins()).isEqualTo(1);
        assertThat(stat.getLosses()).isZero();
    }

    @Test
    void loss_againstEqualOpponent_losesHalfOfK() {
        TrainerStat stat = statWithElo(1200);

        stat.recordLoss(1200);

        assertThat(stat.getElo()).isEqualTo(1184);   // 32 * (0 - 0.5)
        assertThat(stat.getLosses()).isEqualTo(1);
        assertThat(stat.getWins()).isZero();
    }

    @Test
    void underdogWin_gainsMuchMore_thanFavouriteWin() {
        TrainerStat underdog = statWithElo(1000);
        TrainerStat favourite = statWithElo(1400);

        underdog.recordWin(1400);     // esperado 1/11 -> 32 * (1 - 0.0909) = 29.09 -> 29
        favourite.recordWin(1000);    // esperado 10/11 -> 32 * (1 - 0.9091) = 2.91 -> 3

        assertThat(underdog.getElo()).isEqualTo(1029);
        assertThat(favourite.getElo()).isEqualTo(1403);
    }

    @Test
    void favouriteLoss_losesMuchMore_thanUnderdogLoss() {
        TrainerStat favourite = statWithElo(1400);
        TrainerStat underdog = statWithElo(1000);

        favourite.recordLoss(1000);   // 32 * (0 - 0.9091) = -29.09 -> -29
        underdog.recordLoss(1400);    // 32 * (0 - 0.0909) = -2.91 -> -3

        assertThat(favourite.getElo()).isEqualTo(1371);
        assertThat(underdog.getElo()).isEqualTo(997);
    }

    @Test
    void equalRatings_isZeroSum_winnerGainsWhatLoserLoses() {
        TrainerStat winner = statWithElo(1500);
        TrainerStat loser = statWithElo(1500);
        int winnerEloBefore = winner.getElo();
        int loserEloBefore = loser.getElo();

        // Los dos ELO se leen ANTES de modificar ninguno (así lo hace TrainerService.registerResult)
        int winnerElo = winner.getElo();
        int loserElo = loser.getElo();
        winner.recordWin(loserElo);
        loser.recordLoss(winnerElo);

        assertThat(winner.getElo() - winnerEloBefore).isEqualTo(loserEloBefore - loser.getElo());
    }

    @Test
    void eloNeverDropsBelowZero() {
        TrainerStat stat = statWithElo(5);

        stat.recordLoss(5);           // cambio -16 -> 5 - 16 = -11 -> se queda en 0

        assertThat(stat.getElo()).isZero();

        stat.recordLoss(5000);        // otra derrota: sigue en 0, no negativo
        assertThat(stat.getElo()).isZero();
        assertThat(stat.getLosses()).isEqualTo(2);
    }

    @Test
    void manyResults_accumulateCounters() {
        TrainerStat stat = statWithElo(1200);

        for (int i = 0; i < 5; i++) stat.recordWin(1200);
        for (int i = 0; i < 3; i++) stat.recordLoss(1200);

        assertThat(stat.getWins()).isEqualTo(5);
        assertThat(stat.getLosses()).isEqualTo(3);
        assertThat(stat.getElo()).isGreaterThan(1200);   // 5 victorias contra 3 derrotas: sube
    }

    @Test
    void winsAlwaysRaiseElo_andLossesNeverRaiseIt() {
        // Independientemente de la diferencia de nivel, ganar nunca baja y perder nunca sube
        int[] opponents = {0, 400, 1200, 2000, 3000};
        for (int opponent : opponents) {
            TrainerStat w = statWithElo(1200);
            TrainerStat l = statWithElo(1200);
            w.recordWin(opponent);
            l.recordLoss(opponent);

            assertThat(w.getElo()).as("victoria contra %d", opponent).isGreaterThanOrEqualTo(1200);
            assertThat(l.getElo()).as("derrota contra %d", opponent).isLessThanOrEqualTo(1200);
        }
    }
}
