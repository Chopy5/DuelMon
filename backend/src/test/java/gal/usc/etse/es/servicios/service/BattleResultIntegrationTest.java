package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.ApiTestBase;
import gal.usc.etse.es.servicios.exception.BattleConflictException;
import gal.usc.etse.es.servicios.exception.InvalidInputException;
import gal.usc.etse.es.servicios.exception.TeamNotFoundException;
import gal.usc.etse.es.servicios.model.battle.BattleSession;
import gal.usc.etse.es.servicios.model.dto.DeleteAccountRequest;
import gal.usc.etse.es.servicios.model.entity.Friendship;
import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.enums.BattleMode;
import gal.usc.etse.es.servicios.model.event.BattleFinishedEvent;
import gal.usc.etse.es.servicios.repository.FriendshipRepository;
import gal.usc.etse.es.servicios.service.TeamBuilderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Fin de combate (BattleResultListener -> FriendService.registerResult + TrainerService.registerResult)
// y reglas de creación de combates (un combate por jugador, cuentas activas, concurrencia).
class BattleResultIntegrationTest extends ApiTestBase {

    private static final int RANDOM = 0;       // posición en "stats": modo random
    private static final int USER_TEAMS = 1;   // posición en "stats": modo user-teams

    @Autowired
    private ApplicationEventPublisher publisher;
    @Autowired
    private FriendshipRepository friendshipRepository;
    @Autowired
    private TeamBuilderService teamBuilderService;

    // ======================================================================
    //  Estadísticas y ELO tras un combate real
    // ======================================================================

    @Test
    void forfeit_updatesWinsLossesAndElo_forBothPlayers_onlyInTheBattleMode() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID battleId = startBattle(a, createTeam(a, TEAM_CHARIZARD), b, createTeam(b, TEAM_BLASTOISE));

        // a se rinde -> gana b. Con los dos a 1200: el ganador sube 16 y el perdedor baja 16
        forfeit(a, battleId);

        assertThat(stat(b, USER_TEAMS, "wins")).isEqualTo(1);
        assertThat(stat(b, USER_TEAMS, "losses")).isZero();
        assertThat(stat(b, USER_TEAMS, "elo")).isEqualTo(1216);
        assertThat(stat(a, USER_TEAMS, "losses")).isEqualTo(1);
        assertThat(stat(a, USER_TEAMS, "wins")).isZero();
        assertThat(stat(a, USER_TEAMS, "elo")).isEqualTo(1184);
        // El otro modo (random) no se toca
        for (Trainer t : List.of(a, b)) {
            assertThat(stat(t, RANDOM, "elo")).isEqualTo(1200);
            assertThat(stat(t, RANDOM, "wins")).isZero();
            assertThat(stat(t, RANDOM, "losses")).isZero();
        }
    }

    @Test
    void severalBattles_accumulateAndEloDependsOnTheCurrentRatings() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);

        forfeit(a, startBattle(a, teamA, b, teamB));          // gana b: b 1216, a 1184
        forfeit(b, startBattle(a, teamA, b, teamB));          // gana a: a ahora era el "menos favorito"

        // Esperado de a = 1/(1+10^((1216-1184)/400)) = 0.454 -> +round(32*0.546)= +17 ; b: -17
        assertThat(stat(a, USER_TEAMS, "elo")).isEqualTo(1201);
        assertThat(stat(b, USER_TEAMS, "elo")).isEqualTo(1199);
        assertThat(stat(a, USER_TEAMS, "wins")).isEqualTo(1);
        assertThat(stat(a, USER_TEAMS, "losses")).isEqualTo(1);
        assertThat(stat(b, USER_TEAMS, "wins")).isEqualTo(1);
        assertThat(stat(b, USER_TEAMS, "losses")).isEqualTo(1);
    }

    @Test
    void eventWithoutWinner_isADraw_nobodyChanges() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();

        publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.USER_TEAMS,
                a.getId(), b.getId(), null));

        for (Trainer t : List.of(a, b)) {
            assertThat(stat(t, USER_TEAMS, "elo")).isEqualTo(1200);
            assertThat(stat(t, USER_TEAMS, "wins")).isZero();
            assertThat(stat(t, USER_TEAMS, "losses")).isZero();
        }
    }

    @Test
    void eventInRandomMode_updatesOnlyTheRandomStats() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();

        publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.RANDOM,
                a.getId(), b.getId(), a.getId()));

        assertThat(stat(a, RANDOM, "wins")).isEqualTo(1);
        assertThat(stat(a, RANDOM, "elo")).isEqualTo(1216);
        assertThat(stat(b, RANDOM, "losses")).isEqualTo(1);
        assertThat(stat(b, RANDOM, "elo")).isEqualTo(1184);
        assertThat(stat(a, USER_TEAMS, "elo")).isEqualTo(1200);
        assertThat(stat(b, USER_TEAMS, "elo")).isEqualTo(1200);
    }

    @Test
    void eventWhereTheWinnerIsPlayer2_worksToo() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();

        publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.USER_TEAMS,
                a.getId(), b.getId(), b.getId()));

        assertThat(stat(b, USER_TEAMS, "wins")).isEqualTo(1);
        assertThat(stat(a, USER_TEAMS, "losses")).isEqualTo(1);
    }

    @Test
    void eventWithUnknownTrainers_isIgnoredWithoutError() {
        publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.USER_TEAMS,
                UUID.randomUUID(), UUID.randomUUID(), null));
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.USER_TEAMS, p1, p2, p1));
    }

    @Test
    void eventWithOneKnownAndOneUnknownTrainer_changesNothing() throws Exception {
        Trainer a = newTrainer();

        publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.USER_TEAMS,
                a.getId(), UUID.randomUUID(), a.getId()));

        assertThat(stat(a, USER_TEAMS, "wins")).isZero();
        assertThat(stat(a, USER_TEAMS, "elo")).isEqualTo(1200);
    }

    @Test
    void whenTheLoserDeletedTheirAccount_onlyTheWinnerIsUpdated() throws Exception {
        Trainer winner = newTrainer();
        Trainer loser = newTrainer();
        trainerService.deleteTrainer(loser.getId(), new DeleteAccountRequest(PASSWORD));

        publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.USER_TEAMS,
                winner.getId(), loser.getId(), winner.getId()));

        assertThat(stat(winner, USER_TEAMS, "wins")).isEqualTo(1);
        // El rival estaba a 1200 aunque ya esté anonimizado: se usó su ELO para el cálculo
        assertThat(stat(winner, USER_TEAMS, "elo")).isEqualTo(1216);
    }

    @Test
    void whenTheWinnerDeletedTheirAccount_onlyTheLoserIsUpdated() throws Exception {
        Trainer winner = newTrainer();
        Trainer loser = newTrainer();
        trainerService.deleteTrainer(winner.getId(), new DeleteAccountRequest(PASSWORD));

        publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.USER_TEAMS,
                winner.getId(), loser.getId(), winner.getId()));

        assertThat(stat(loser, USER_TEAMS, "losses")).isEqualTo(1);
        assertThat(stat(loser, USER_TEAMS, "elo")).isEqualTo(1184);
    }

    // ======================================================================
    //  Cara a cara entre amigos
    // ======================================================================

    @Test
    void forfeit_betweenFriends_recordsHeadToHeadOnlyInTheModeOfTheBattle() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        makeFriends(a, b);
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);

        forfeit(a, startBattle(a, teamA, b, teamB));    // gana b
        forfeit(b, startBattle(a, teamA, b, teamB));    // gana a

        Friendship f = friendshipRepository.findBetween(a.getId(), b.getId()).orElseThrow();
        // Cada uno ganó una vez en el modo de equipos propios; el modo random sigue a cero
        assertThat(f.getTeamsH2H().getTrainer1Wins()).isEqualTo(1);
        assertThat(f.getTeamsH2H().getTrainer2Wins()).isEqualTo(1);
        assertThat(f.getRandomH2H().getTrainer1Wins()).isZero();
        assertThat(f.getRandomH2H().getTrainer2Wins()).isZero();
    }

    @Test
    void eventBetweenFriendsInRandomMode_recordsInTheRandomHeadToHead() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        makeFriends(a, b);

        publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.RANDOM,
                a.getId(), b.getId(), a.getId()));

        Friendship f = friendshipRepository.findBetween(a.getId(), b.getId()).orElseThrow();
        assertThat(f.getRandomH2H().getTrainer1Wins() + f.getRandomH2H().getTrainer2Wins()).isEqualTo(1);
        assertThat(f.getTeamsH2H().getTrainer1Wins() + f.getTeamsH2H().getTrainer2Wins()).isZero();
    }

    @Test
    void forfeit_betweenNonFriends_stillUpdatesStats_andCreatesNoFriendship() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID battleId = startBattle(a, createTeam(a, TEAM_CHARIZARD), b, createTeam(b, TEAM_BLASTOISE));

        forfeit(a, battleId);

        assertThat(friendshipRepository.findBetween(a.getId(), b.getId())).isEmpty();
        assertThat(stat(b, USER_TEAMS, "wins")).isEqualTo(1);
    }

    @Test
    void drawBetweenFriends_doesNotTouchTheHeadToHead() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        makeFriends(a, b);

        publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.USER_TEAMS,
                a.getId(), b.getId(), null));

        Friendship f = friendshipRepository.findBetween(a.getId(), b.getId()).orElseThrow();
        assertThat(f.getTeamsH2H().getTrainer1Wins() + f.getTeamsH2H().getTrainer2Wins()).isZero();
    }

    // ======================================================================
    //  Concurrencia: no se pierden actualizaciones (hallazgo R1 / P19)
    // ======================================================================

    @Test
    void concurrentResults_neverLoseAnUpdate_winsEqualSuccessfulEvents() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        makeFriends(a, b);
        int threads = 4;

        // Cada hilo publica un fin de combate donde gana a. Si alguno falla tras agotar los reintentos
        // (ConcurrencyFailureException) NO cuenta; lo que importa es que lo registrado == lo que tuvo éxito.
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                try {
                    publisher.publishEvent(new BattleFinishedEvent(UUID.randomUUID(), BattleMode.USER_TEAMS,
                            a.getId(), b.getId(), a.getId()));
                    return true;
                } catch (RuntimeException e) {
                    return false;
                }
            });
        }
        int successes = (int) runTogether(tasks).stream().filter(Boolean::booleanValue).count();

        assertThat(successes).isGreaterThanOrEqualTo(1);
        assertThat(stat(a, USER_TEAMS, "wins")).isEqualTo(successes);
        assertThat(stat(b, USER_TEAMS, "losses")).isEqualTo(successes);
        Friendship f = friendshipRepository.findBetween(a.getId(), b.getId()).orElseThrow();
        assertThat(f.getTeamsH2H().getTrainer1Wins() + f.getTeamsH2H().getTrainer2Wins()).isEqualTo(successes);
    }

    // ======================================================================
    //  Reglas de createBattle
    // ======================================================================

    @Test
    void createBattle_againstYourself_isRejected() throws Exception {
        Trainer a = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);

        assertThatThrownBy(() -> battleService.createBattle(BattleMode.USER_TEAMS, a.getId(), teamA, a.getId(), teamA))
                .isInstanceOf(InvalidInputException.class);
        assertThat(battleRegistry.activeOf(a.getId())).isEmpty();
    }

    @Test
    void createBattle_withATeamThatIsNotYours_isRejectedWith404Semantics() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);

        // a intenta usar el equipo de b
        assertThatThrownBy(() -> battleService.createBattle(BattleMode.USER_TEAMS, a.getId(), teamB, b.getId(), teamB))
                .isInstanceOf(TeamNotFoundException.class);
        assertThatThrownBy(() -> battleService.createBattle(BattleMode.USER_TEAMS, a.getId(), UUID.randomUUID(), b.getId(), teamB))
                .isInstanceOf(TeamNotFoundException.class);
        assertThat(battleRegistry.activeOf(a.getId())).isEmpty();
        assertThat(battleRegistry.activeOf(b.getId())).isEmpty();
    }

    @Test
    void createBattle_whenAnAccountWasDeleted_isRejected_andRegistersNothing() throws Exception {
        Trainer a = newTrainer();
        Trainer gone = newTrainer();
        Trainer c = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamC = createTeam(c, TEAM_BLASTOISE);
        UUID teamGone = createTeam(gone, TEAM_VENUSAUR);
        // Equipos ya cargados (deleteTrainer borra los equipos de la BD)
        PokemonTeam loadedA = teamBuilderService.getTeamForBattle(a.getId(), teamA);
        PokemonTeam loadedGone = teamBuilderService.getTeamForBattle(gone.getId(), teamGone);
        trainerService.deleteTrainer(gone.getId(), new DeleteAccountRequest(PASSWORD));

        assertThatThrownBy(() -> battleService.createBattle(BattleMode.USER_TEAMS,
                a.getId(), loadedA, gone.getId(), loadedGone))
                .isInstanceOf(BattleConflictException.class);

        // Regresión (hallazgo N1): el intento fallido no deja un combate fantasma que bloquee a a
        assertThat(battleRegistry.activeOf(a.getId())).isEmpty();
        assertThat(battleService.hasActiveBattle(a.getId())).isFalse();
        // Y a puede combatir contra otra persona sin problema
        UUID battleId = startBattle(a, teamA, c, teamC);
        assertThat(battleService.hasActiveBattle(a.getId())).isTrue();
        assertThat(battleId).isNotNull();
    }

    @Test
    void createBattle_oneActiveBattlePerPlayer_asPlayer1AndAsPlayer2() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        UUID teamC = createTeam(c, TEAM_VENUSAUR);
        startBattle(a, teamA, b, teamB);

        // a ya está combatiendo: ni como P1 ni como P2 puede entrar en otro
        assertThatThrownBy(() -> startBattle(a, teamA, c, teamC)).isInstanceOf(BattleConflictException.class);
        assertThatThrownBy(() -> startBattle(c, teamC, a, teamA)).isInstanceOf(BattleConflictException.class);
        // b (el rival) tampoco
        assertThatThrownBy(() -> startBattle(b, teamB, c, teamC)).isInstanceOf(BattleConflictException.class);
        // c no se vio afectado
        assertThat(battleService.hasActiveBattle(c.getId())).isFalse();
        assertThat(battleRegistry.activeOf(a.getId())).hasSize(1);
    }

    @Test
    void createBattle_isAllowedAgainOnceTheBattleEnds() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        UUID first = startBattle(a, teamA, b, teamB);
        forfeit(a, first);

        assertThat(battleService.hasActiveBattle(a.getId())).isFalse();
        UUID second = startBattle(a, teamA, b, teamB);

        assertThat(second).isNotEqualTo(first);
        assertThat(battleService.hasActiveBattle(a.getId())).isTrue();
    }

    @Test
    void concurrentCreateBattle_samePlayerInTwoBattles_exactlyOneWins() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        Trainer c = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);
        UUID teamC = createTeam(c, TEAM_VENUSAUR);

        List<Callable<Boolean>> tasks = List.of(
                () -> tryCreate(a, teamA, b, teamB),
                () -> tryCreate(c, teamC, a, teamA));
        List<Boolean> results = runTogether(tasks);

        assertThat(results.stream().filter(Boolean::booleanValue).count()).isEqualTo(1);
        assertThat(battleRegistry.activeOf(a.getId())).hasSize(1);
    }

    @Test
    void concurrentCreateBattle_manyAttemptsForTheSamePair_exactlyOneWins() throws Exception {
        Trainer a = newTrainer();
        Trainer b = newTrainer();
        UUID teamA = createTeam(a, TEAM_CHARIZARD);
        UUID teamB = createTeam(b, TEAM_BLASTOISE);

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> tryCreate(a, teamA, b, teamB));
        }
        List<Boolean> results = runTogether(tasks);

        assertThat(results.stream().filter(Boolean::booleanValue).count()).isEqualTo(1);
        List<BattleSession> active = battleRegistry.activeOf(a.getId());
        assertThat(active).hasSize(1);
        assertThat(battleRegistry.activeOf(b.getId())).hasSize(1);
    }

    // ======================================================================
    //  Auxiliares
    // ======================================================================

    private boolean tryCreate(Trainer p1, UUID team1, Trainer p2, UUID team2) {
        try {
            startBattle(p1, team1, p2, team2);
            return true;
        } catch (BattleConflictException e) {
            return false;
        }
    }

    // Lanza todas las tareas a la vez (cada hilo espera a que estén todos listos) y devuelve sus resultados
    private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            CountDownLatch ready = new CountDownLatch(tasks.size());
            CountDownLatch go = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            ready.await();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private void forfeit(Trainer who, UUID battleId) throws Exception {
        mockMvc.perform(post(API + "/battles/{id}/forfeit", battleId).with(as(who)))
                .andExpect(status().isNoContent());
    }

    // Lee una estadística del perfil propio: modeIndex 0 = random, 1 = user-teams
    private int stat(Trainer t, int modeIndex, String field) throws Exception {
        String body = bodyOf(mockMvc.perform(get(API + "/me").with(as(t))).andExpect(status().isOk()));
        Integer value = read(body, "$.stats[" + modeIndex + "]." + field);
        return value;
    }

    private void makeFriends(Trainer a, Trainer b) throws Exception {
        String requestId = read(bodyOf(mockMvc.perform(post(API + "/me/friend-requests").with(as(a))
                .contentType(JSON).content("{\"trainerId\":\"%s\"}".formatted(b.getId())))
                .andExpect(status().isCreated())), "$.id");
        mockMvc.perform(post(API + "/me/friend-requests/{id}/accept", requestId).with(as(b)))
                .andExpect(status().isCreated());
    }
}
