package gal.usc.etse.es.servicios;

import gal.usc.etse.es.servicios.exceptions.InvalidBattleActionException;
import gal.usc.etse.es.servicios.model.battle.BattleAction;
import gal.usc.etse.es.servicios.model.battle.BattleEvent;
import gal.usc.etse.es.servicios.model.battle.BattleLogEntry;
import gal.usc.etse.es.servicios.model.battle.BattlePhase;
import gal.usc.etse.es.servicios.model.battle.BattlePokemon;
import gal.usc.etse.es.servicios.model.battle.BattleSession;
import gal.usc.etse.es.servicios.model.battle.PlayerSlot;
import gal.usc.etse.es.servicios.model.battle.TypeChart;
import gal.usc.etse.es.servicios.model.entity.MoveEffect;
import gal.usc.etse.es.servicios.model.entity.MovementData;
import gal.usc.etse.es.servicios.model.entity.PokemonData;
import gal.usc.etse.es.servicios.model.entity.PokemonInTeam;
import gal.usc.etse.es.servicios.model.entity.PokemonMovement;
import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import gal.usc.etse.es.servicios.model.enums.BattleMode;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.model.enums.PrimaryStatusType;
import gal.usc.etse.es.servicios.model.enums.SideConditionType;
import gal.usc.etse.es.servicios.model.enums.StatType;
import gal.usc.etse.es.servicios.model.enums.Target;
import gal.usc.etse.es.servicios.model.enums.VolatileStatusType;
import gal.usc.etse.es.servicios.service.BattleEngine;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BattleEngineTest {

    private final BattleEngine engine = new BattleEngine();

    @Test
    void sameSeedAndActionsProduceIdenticalBattleLog() {
        MovementData tackle = physicalMove("tackle", PokemonType.NORMAL, 50, 100, 35, 0, List.of());
        MovementData quick = physicalMove("quick-attack", PokemonType.NORMAL, 40, 100, 30, 1, List.of());
        UUID p1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID p2 = UUID.fromString("00000000-0000-0000-0000-000000000002");

        BattleSession s1 = new BattleSession(UUID.randomUUID(), BattleMode.USER_TEAMS,
                p1, team(mon("a", 1, PokemonType.NORMAL, null, stats(80, 80, 80, 80, 80, 80), tackle, quick)),
                p2, team(mon("b", 2, PokemonType.NORMAL, null, stats(80, 80, 80, 80, 80, 80), tackle, quick)),
                42L);
        BattleSession s2 = new BattleSession(UUID.randomUUID(), BattleMode.USER_TEAMS,
                p1, team(mon("a", 1, PokemonType.NORMAL, null, stats(80, 80, 80, 80, 80, 80), tackle, quick)),
                p2, team(mon("b", 2, PokemonType.NORMAL, null, stats(80, 80, 80, 80, 80, 80), tackle, quick)),
                42L);

        engine.start(s1);
        engine.start(s2);

        for (int t = 0; t < 2; t++) {
            resolveTurn(s1, new BattleAction.UseMove(0), new BattleAction.UseMove(1));
            resolveTurn(s2, new BattleAction.UseMove(0), new BattleAction.UseMove(1));
        }

        assertThat(eventsOf(s1)).isEqualTo(eventsOf(s2));
        assertThat(s1.side(PlayerSlot.P1).getActive().getCurrentHp())
                .isEqualTo(s2.side(PlayerSlot.P1).getActive().getCurrentHp());
        assertThat(s1.side(PlayerSlot.P2).getActive().getCurrentHp())
                .isEqualTo(s2.side(PlayerSlot.P2).getActive().getCurrentHp());
    }

    @Test
    void turnOrderRespectsSwitchPrioritySpeedAndParalysis() {
        MovementData slowMove = physicalMove("tackle", PokemonType.NORMAL, 40, 100, 35, 0, List.of());
        MovementData priorityMove = physicalMove("quick-attack", PokemonType.NORMAL, 40, 100, 30, 1, List.of());

        PokemonInTeam p1Lead = mon("fast", 1, PokemonType.NORMAL, null, stats(100, 80, 80, 80, 80, 120), slowMove);
        PokemonInTeam p1Bench = mon("bench", 2, PokemonType.NORMAL, null, stats(100, 80, 80, 80, 80, 50), slowMove);
        PokemonInTeam p2Lead = mon("slow", 3, PokemonType.NORMAL, null, stats(100, 80, 80, 80, 80, 60), slowMove, priorityMove);

        // 1) Cambio de P2 ocurre antes que ataque con prioridad de P1
        BattleSession s1 = createSession(1L, team(p1Lead, p1Bench), team(p2Lead, p1Bench));
        engine.start(s1);
        int seqBefore = s1.lastSeq();
        resolveTurn(s1, new BattleAction.UseMove(0), new BattleAction.Switch(1));

        List<BattleEvent> turnEvents = eventsAfter(s1, seqBefore);
        assertThat(turnEvents)
                .filteredOn(e -> e instanceof BattleEvent.SwitchedIn || e instanceof BattleEvent.MoveUsed)
                .containsExactly(
                        new BattleEvent.SwitchedIn(PlayerSlot.P2, "bench", "bench", 100),
                        new BattleEvent.MoveUsed(PlayerSlot.P1, "tackle", "tackle")
                );

        // 2) Prioridad +1 supera a mayor velocidad
        BattleSession s2 = createSession(2L,
                team(mon("fast", 1, PokemonType.NORMAL, null, stats(100, 80, 80, 80, 80, 120), slowMove)),
                team(mon("slow", 3, PokemonType.NORMAL, null, stats(100, 80, 80, 80, 80, 60), slowMove, priorityMove)));
        engine.start(s2);
        seqBefore = s2.lastSeq();
        resolveTurn(s2, new BattleAction.UseMove(0), new BattleAction.UseMove(1));

        assertThat(eventsAfter(s2, seqBefore))
                .filteredOn(e -> e instanceof BattleEvent.MoveUsed)
                .extracting(e -> ((BattleEvent.MoveUsed) e).side())
                .containsExactly(PlayerSlot.P2, PlayerSlot.P1);

        // 3) Parálisis reduce la velocidad a la mitad (120 base -> 140 lv50 -> 70; 90 base -> 110 lv50)
        // Probamos en el primer turno en que P1 no quede bloqueado por el 25% de parálisis: P2 siempre va primero.
        BattleSession s3 = createSession(1L,
                team(mon("fast-para", 1, PokemonType.NORMAL, null, stats(200, 40, 120, 40, 120, 120), slowMove)),
                team(mon("medium", 2, PokemonType.NORMAL, null, stats(200, 40, 120, 40, 120, 90), slowMove)));
        engine.start(s3);
        s3.side(PlayerSlot.P1).getActive().setStatus(PrimaryStatusType.PARALYSIS);

        List<PlayerSlot> moveOrder = List.of();
        for (int attempt = 0; attempt < 5; attempt++) {
            seqBefore = s3.lastSeq();
            resolveTurn(s3, new BattleAction.UseMove(0), new BattleAction.UseMove(0));
            moveOrder = eventsAfter(s3, seqBefore).stream()
                    .filter(e -> e instanceof BattleEvent.MoveUsed)
                    .map(e -> ((BattleEvent.MoveUsed) e).side())
                    .toList();
            if (moveOrder.size() == 2) break;
        }
        assertThat(moveOrder).containsExactly(PlayerSlot.P2, PlayerSlot.P1);
    }

    @Test
    void typeChartAndImmunitiesWorkIncludingElectricStatusVsGround() {
        assertThat(TypeChart.effectiveness(PokemonType.FIRE, List.of(PokemonType.BUG, PokemonType.GRASS))).isEqualTo(4.0);
        assertThat(TypeChart.effectiveness(PokemonType.ELECTRIC, List.of(PokemonType.GROUND))).isEqualTo(0.0);
        assertThat(TypeChart.effectiveness(PokemonType.FIGHTING, List.of(PokemonType.GHOST))).isEqualTo(0.0);

        MovementData thunderWave = statusMove("thunder-wave", PokemonType.ELECTRIC, Target.FOE,
                List.of(new MoveEffect.PrimaryStatus(PrimaryStatusType.PARALYSIS, 100, List.of())));
        MovementData growl = statusMove("growl", PokemonType.NORMAL, Target.FOE,
                List.of(new MoveEffect.StatChange(StatType.ATK, -1, 100, Target.FOE)));

        BattleSession session = createSession(10L,
                team(mon("pikachu", 25, PokemonType.ELECTRIC, null, stats(60, 55, 40, 50, 50, 90), thunderWave)),
                team(mon("dugtrio", 51, PokemonType.GROUND, null, stats(60, 100, 50, 50, 70, 120), growl)));
        engine.start(session);

        int seqBefore = session.lastSeq();
        resolveTurn(session, new BattleAction.UseMove(0), new BattleAction.UseMove(0));

        assertThat(session.side(PlayerSlot.P2).getActive().getStatus()).isNull();
        assertThat(eventsAfter(session, seqBefore))
                .contains(new BattleEvent.MoveEffectiveness(PlayerSlot.P2, BattleEvent.EffectivenessLevel.NO_EFFECT));
    }

    @Test
    void struggleTriggersWhenAllMovesHaveZeroPpAndDealsQuarterMaxHpRecoil() {
        MovementData tackle = physicalMove("tackle", PokemonType.NORMAL, 40, 100, 1, 0, List.of());
        MovementData splash = statusMove("splash", PokemonType.NORMAL, Target.SELF, List.of());

        PokemonInTeam p1 = mon("p1", 1, PokemonType.NORMAL, null, stats(100, 80, 80, 80, 80, 100), tackle);
        PokemonInTeam p2 = mon("p2", 2, PokemonType.GHOST, null, stats(100, 80, 80, 80, 80, 50), splash);

        BattleSession session = createSession(5L, team(p1), team(p2));
        engine.start(session);

        // Agotamos los PP de todos los movimientos de P1
        for (PokemonMovement pm : session.side(PlayerSlot.P1).getActive().getMoves()) {
            pm.setRemainingPP(0);
        }

        // Con 0 PP en todos, validateAction permite elegir cualquier slot (usará Struggle)
        engine.validateAction(session, PlayerSlot.P1, new BattleAction.UseMove(0));

        int p1MaxHp = session.side(PlayerSlot.P1).getActive().getMaxHp();
        int seqBefore = session.lastSeq();
        resolveTurn(session, new BattleAction.UseMove(0), new BattleAction.UseMove(0));

        // P2 es Fantasma, pero Struggle no tiene tipo y le golpea igual; P1 sufre 1/4 de recoil
        assertThat(eventsAfter(session, seqBefore))
                .contains(new BattleEvent.MoveUsed(PlayerSlot.P1, "struggle", "Struggle"));
        assertThat(session.side(PlayerSlot.P2).getActive().getCurrentHp())
                .isLessThan(session.side(PlayerSlot.P2).getActive().getMaxHp());
        assertThat(session.side(PlayerSlot.P1).getActive().getCurrentHp())
                .isEqualTo(p1MaxHp - Math.max(1, (int) Math.round(p1MaxHp * 0.25)));
    }

    @Test
    void rechargeAndChargeMovesLockNextTurnAndResolve() {
        MovementData hyperBeam = specialMove("hyper-beam", PokemonType.NORMAL, 150, 100, 5, 0,
                List.of(new MoveEffect.Recharge()));
        MovementData solarBeam = specialMove("solar-beam", PokemonType.GRASS, 120, 100, 10, 0,
                List.of(new MoveEffect.Charge()));
        MovementData splash = statusMove("splash", PokemonType.NORMAL, Target.SELF, List.of());

        // 1) Hyper Beam obliga a recargar en el turno siguiente (sin pedir acción al jugador)
        BattleSession rechargeSession = createSession(7L,
                team(mon("beam", 1, PokemonType.NORMAL, null, stats(120, 80, 80, 120, 80, 100), hyperBeam)),
                team(mon("tank", 2, PokemonType.ROCK, null, stats(200, 60, 120, 60, 120, 50), splash)));
        engine.start(rechargeSession);

        resolveTurn(rechargeSession, new BattleAction.UseMove(0), new BattleAction.UseMove(0));
        BattlePokemon beamMon = rechargeSession.side(PlayerSlot.P1).getActive();
        assertThat(beamMon.isMustRecharge()).isTrue();
        assertThat(rechargeSession.isWaitingFor(PlayerSlot.P1)).isFalse();
        assertThat(rechargeSession.isWaitingFor(PlayerSlot.P2)).isTrue();

        int seqBefore = rechargeSession.lastSeq();
        rechargeSession.side(PlayerSlot.P2).setPendingAction(new BattleAction.UseMove(0));
        assertThat(rechargeSession.readyToResolve()).isTrue();
        engine.resolve(rechargeSession);

        assertThat(beamMon.isMustRecharge()).isFalse();
        assertThat(eventsAfter(rechargeSession, seqBefore))
                .contains(new BattleEvent.CannotMove(PlayerSlot.P1, BattleEvent.CannotMoveReason.RECHARGE));

        // 2) Solar Beam carga en turno 1 y ejecuta en turno 2 sin pedir acción a P1
        BattleSession chargeSession = createSession(8L,
                team(mon("grass", 3, PokemonType.GRASS, null, stats(100, 80, 80, 100, 80, 100), solarBeam)),
                team(mon("water", 9, PokemonType.WATER, null, stats(200, 60, 100, 60, 100, 50), splash)));
        engine.start(chargeSession);

        seqBefore = chargeSession.lastSeq();
        resolveTurn(chargeSession, new BattleAction.UseMove(0), new BattleAction.UseMove(0));
        BattlePokemon grassMon = chargeSession.side(PlayerSlot.P1).getActive();
        assertThat(grassMon.isCharging()).isTrue();
        assertThat(chargeSession.isWaitingFor(PlayerSlot.P1)).isFalse();
        assertThat(eventsAfter(chargeSession, seqBefore))
                .contains(new BattleEvent.Charging(PlayerSlot.P1, "solar-beam"));

        seqBefore = chargeSession.lastSeq();
        chargeSession.side(PlayerSlot.P2).setPendingAction(new BattleAction.UseMove(0));
        engine.resolve(chargeSession);

        assertThat(grassMon.isCharging()).isFalse();
        assertThat(chargeSession.side(PlayerSlot.P2).getActive().getCurrentHp())
                .isLessThan(chargeSession.side(PlayerSlot.P2).getActive().getMaxHp());
        assertThat(eventsAfter(chargeSession, seqBefore))
                .contains(new BattleEvent.MoveUsed(PlayerSlot.P1, "solar-beam", "solar-beam"));
    }

    @Test
    void forcedSwitchAndToxicResetAndTieHandling() {
        MovementData fireBlast = specialMove("fire-blast", PokemonType.FIRE, 120, 100, 5, 0, List.of());
        MovementData toxic = statusMove("toxic", PokemonType.POISON, Target.FOE,
                List.of(new MoveEffect.PrimaryStatus(PrimaryStatusType.TOXIC, 100, List.of())));
        MovementData splash = statusMove("splash", PokemonType.NORMAL, Target.SELF, List.of());
        MovementData explosion = physicalMove("explosion", PokemonType.NORMAL, 250, 100, 5, 0,
                List.of(new MoveEffect.SelfFaint()));

        // 1) Cambio forzoso tras K.O. con banquillo vivo
        BattleSession switchSession = createSession(9L,
                team(mon("charizard", 6, PokemonType.FIRE, PokemonType.FLYING, stats(100, 84, 78, 120, 85, 110), fireBlast)),
                team(
                        mon("parasect", 47, PokemonType.BUG, PokemonType.GRASS, stats(60, 95, 80, 60, 80, 30), splash),
                        mon("blastoise", 9, PokemonType.WATER, null, stats(100, 83, 100, 85, 105, 78), splash)
                ));
        engine.start(switchSession);
        resolveTurn(switchSession, new BattleAction.UseMove(0), new BattleAction.UseMove(0));

        assertThat(switchSession.getPhase()).isEqualTo(BattlePhase.WAITING_SWITCH);
        assertThat(switchSession.isWaitingFor(PlayerSlot.P2)).isTrue();
        assertThat(switchSession.isWaitingFor(PlayerSlot.P1)).isFalse();

        // No puede usar movimiento en WAITING_SWITCH
        assertThatThrownBy(() -> engine.validateAction(switchSession, PlayerSlot.P2, new BattleAction.UseMove(0)))
                .isInstanceOf(InvalidBattleActionException.class);
        // No puede cambiar al Pokémon debilitado en slot 0
        assertThatThrownBy(() -> engine.validateAction(switchSession, PlayerSlot.P2, new BattleAction.Switch(0)))
                .isInstanceOf(InvalidBattleActionException.class);

        switchSession.side(PlayerSlot.P2).setPendingAction(new BattleAction.Switch(1));
        engine.resolve(switchSession);
        assertThat(switchSession.getPhase()).isEqualTo(BattlePhase.WAITING_ACTIONS);
        assertThat(switchSession.getTurn()).isEqualTo(2);
        assertThat(switchSession.side(PlayerSlot.P2).getActiveIndex()).isEqualTo(1);

        // 2) Toxic incrementa su contador en fin de turno y se reinicia al salir del campo
        BattleSession toxicSession = createSession(11L,
                team(
                        mon("setter", 1, PokemonType.POISON, null, stats(120, 60, 90, 60, 90, 100), toxic, splash),
                        mon("other", 2, PokemonType.NORMAL, null, stats(120, 60, 90, 60, 90, 50), splash)
                ),
                team(
                        mon("target", 3, PokemonType.NORMAL, null, stats(140, 60, 90, 60, 90, 50), splash),
                        mon("ally", 4, PokemonType.NORMAL, null, stats(140, 60, 90, 60, 90, 50), splash)
                ));
        engine.start(toxicSession);
        resolveTurn(toxicSession, new BattleAction.UseMove(0), new BattleAction.UseMove(0));
        BattlePokemon poisoned = toxicSession.side(PlayerSlot.P2).getActive();
        assertThat(poisoned.getStatus()).isEqualTo(PrimaryStatusType.TOXIC);
        assertThat(poisoned.getStatusCounter()).isEqualTo(1);

        resolveTurn(toxicSession, new BattleAction.UseMove(1), new BattleAction.Switch(1));
        assertThat(poisoned.getStatus()).isEqualTo(PrimaryStatusType.TOXIC);
        assertThat(poisoned.getStatusCounter()).isEqualTo(0);

        // 3) SelfFaint que debilita a ambos bandos termina en empate (winner == null)
        BattleSession tieSession = createSession(12L,
                team(mon("bomber", 101, PokemonType.NORMAL, null, stats(100, 150, 70, 80, 80, 120), explosion)),
                team(mon("fragile", 63, PokemonType.NORMAL, null, stats(40, 20, 20, 20, 20, 50), splash)));
        engine.start(tieSession);
        resolveTurn(tieSession, new BattleAction.UseMove(0), new BattleAction.UseMove(0));

        assertThat(tieSession.getPhase()).isEqualTo(BattlePhase.FINISHED);
        assertThat(tieSession.getWinner()).isNull();
    }

    @Test
    void sideConditionsFixedOhkoAndLeechSeedWork() {
        MovementData reflect = statusMove("reflect", PokemonType.PSYCHIC, Target.ALLY_SIDE,
                List.of(new MoveEffect.SideCondition(SideConditionType.REFLECT, 2)));
        MovementData leechSeed = statusMove("leech-seed", PokemonType.GRASS, Target.FOE,
                List.of(new MoveEffect.VolatileStatus(VolatileStatusType.LEECH_SEED, 100, List.of())));
        MovementData seismicToss = physicalMove("seismic-toss", PokemonType.FIGHTING, 1, 100, 20, 0,
                List.of(new MoveEffect.FixedDamage("level", List.of(PokemonType.GHOST))));
        MovementData fissure = physicalMove("fissure", PokemonType.GROUND, 1, 100, 5, 0,
                List.of(new MoveEffect.Ohko(List.of(PokemonType.FLYING))));
        MovementData tackle = physicalMove("tackle", PokemonType.NORMAL, 40, 100, 35, 0, List.of());

        BattleSession session = createSession(15L,
                team(mon("bulba", 1, PokemonType.GRASS, null, stats(100, 80, 80, 80, 80, 100),
                        reflect, leechSeed, seismicToss, fissure)),
                team(mon("tank", 2, PokemonType.NORMAL, null, stats(160, 80, 80, 80, 80, 50), tackle)));
        engine.start(session);

        // Turno 1: Reflect (duración 2 -> al fin de turno 1 queda 1)
        resolveTurn(session, new BattleAction.UseMove(0), new BattleAction.UseMove(0));
        assertThat(session.side(PlayerSlot.P1).getConditions()).containsEntry(SideConditionType.REFLECT, 1);

        // Turno 2: Leech Seed + expira Reflect al fin de turno 2
        int hpBeforeT2 = session.side(PlayerSlot.P2).getActive().getCurrentHp();
        resolveTurn(session, new BattleAction.UseMove(1), new BattleAction.UseMove(0));
        assertThat(session.side(PlayerSlot.P1).getConditions()).doesNotContainKey(SideConditionType.REFLECT);
        assertThat(session.side(PlayerSlot.P2).getActive().hasVolatile(VolatileStatusType.LEECH_SEED)).isTrue();
        assertThat(session.side(PlayerSlot.P2).getActive().getCurrentHp()).isLessThan(hpBeforeT2);

        // Turno 3: Seismic Toss quita exactamente LEVEL (50) + Leech Seed
        int p2HpBeforeT3 = session.side(PlayerSlot.P2).getActive().getCurrentHp();
        resolveTurn(session, new BattleAction.UseMove(2), new BattleAction.UseMove(0));
        int leechDamage = Math.max(1, session.side(PlayerSlot.P2).getActive().getMaxHp() / 8);
        assertThat(session.side(PlayerSlot.P2).getActive().getCurrentHp())
                .isEqualTo(Math.max(0, p2HpBeforeT3 - BattleEngine.LEVEL - leechDamage));

        // Turno 4: Fissure debilita de un golpe
        resolveTurn(session, new BattleAction.UseMove(3), new BattleAction.UseMove(0));
        assertThat(session.getPhase()).isEqualTo(BattlePhase.FINISHED);
        assertThat(session.getWinner()).isEqualTo(PlayerSlot.P1);
    }

    // ---- Helpers ----

    private void resolveTurn(BattleSession s, BattleAction p1Action, BattleAction p2Action) {
        s.side(PlayerSlot.P1).setPendingAction(p1Action);
        s.side(PlayerSlot.P2).setPendingAction(p2Action);
        engine.resolve(s);
    }

    private BattleSession createSession(long seed, PokemonTeam t1, PokemonTeam t2) {
        return new BattleSession(UUID.randomUUID(), BattleMode.USER_TEAMS,
                UUID.randomUUID(), t1, UUID.randomUUID(), t2, seed);
    }

    private static List<BattleEvent> eventsOf(BattleSession s) {
        return s.updateFor(PlayerSlot.P1, 0).entries().stream().map(BattleLogEntry::event).toList();
    }

    private static List<BattleEvent> eventsAfter(BattleSession s, int seq) {
        return s.updateFor(PlayerSlot.P1, seq).entries().stream().map(BattleLogEntry::event).toList();
    }

    private static PokemonStats stats(int hp, int atk, int def, int spa, int spd, int spe) {
        return new PokemonStats(hp, atk, def, spa, spd, spe);
    }

    private static MovementData physicalMove(String id, PokemonType type, int power, Integer acc,
                                             int pp, int priority, List<MoveEffect> effects) {
        return new MovementData(id, id, type, MoveClass.PHYSICAL, power, acc, pp, priority, Target.FOE, effects);
    }

    private static MovementData specialMove(String id, PokemonType type, int power, Integer acc,
                                            int pp, int priority, List<MoveEffect> effects) {
        return new MovementData(id, id, type, MoveClass.SPECIAL, power, acc, pp, priority, Target.FOE, effects);
    }

    private static MovementData statusMove(String id, PokemonType type, Target target, List<MoveEffect> effects) {
        return new MovementData(id, id, type, MoveClass.STATUS, null, 100, 20, 0, target, effects);
    }

    private static PokemonInTeam mon(String id, int number, PokemonType primary, @Nullable PokemonType secondary,
                                     PokemonStats stats, MovementData... moves) {
        Set<MovementData> learnset = new LinkedHashSet<>(List.of(moves));
        PokemonData data = new PokemonData(id, number, id, primary, secondary, stats, learnset);
        List<PokemonMovement> moveList = List.of(moves).stream().map(PokemonMovement::new).toList();
        return new PokemonInTeam(data, moveList);
    }

    private static PokemonTeam team(PokemonInTeam... members) {
        return new PokemonTeam(List.of(members));
    }
}
