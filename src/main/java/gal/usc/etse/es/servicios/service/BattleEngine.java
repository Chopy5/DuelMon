package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.InvalidBattleActionException;
import gal.usc.etse.es.servicios.model.battle.BattleAction;
import gal.usc.etse.es.servicios.model.battle.BattleEvent;
import gal.usc.etse.es.servicios.model.battle.BattleEvent.CannotMoveReason;
import gal.usc.etse.es.servicios.model.battle.BattleEvent.DamageCause;
import gal.usc.etse.es.servicios.model.battle.BattleEvent.EffectivenessLevel;
import gal.usc.etse.es.servicios.model.battle.BattleEvent.EndReason;
import gal.usc.etse.es.servicios.model.battle.BattleEvent.HealCause;
import gal.usc.etse.es.servicios.model.battle.BattlePhase;
import gal.usc.etse.es.servicios.model.battle.BattlePokemon;
import gal.usc.etse.es.servicios.model.battle.BattleSession;
import gal.usc.etse.es.servicios.model.battle.BattleSide;
import gal.usc.etse.es.servicios.model.battle.PlayerSlot;
import gal.usc.etse.es.servicios.model.battle.TypeChart;
import gal.usc.etse.es.servicios.model.entity.MoveEffect;
import gal.usc.etse.es.servicios.model.entity.MovementData;
import gal.usc.etse.es.servicios.model.entity.PokemonMovement;
import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.model.enums.PrimaryStatusType;
import gal.usc.etse.es.servicios.model.enums.SideConditionType;
import gal.usc.etse.es.servicios.model.enums.StatType;
import gal.usc.etse.es.servicios.model.enums.Target;
import gal.usc.etse.es.servicios.model.enums.VolatileStatusType;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

// Reglas del combate (mecánicas de la última generación). Contrato:
//  - NO conoce usuarios, HTTP, colas ni hilos: solo modifica la BattleSession y emite eventos con session.emit(...)
//  - NO guarda estado propio (bean sin estado): todo está en la sesión
//  - BattleService lo llama siempre con la sesión ya bloqueada
//  - Toda la aleatoriedad sale de session.getRng(): con la misma semilla y las mismas acciones, el combate se repite igual
@Component
public class BattleEngine {

    // Nivel fijo de todos los Pokémon. DEBE coincidir con el que uses en PokemonInTeam.calculateFinalStats()
    public static final int LEVEL = 50;

    // Movimiento de último recurso cuando a un Pokémon no le quedan PP en ninguno (sin tipo, retroceso = 1/4 de su HP máx.)
    private static final MovementData STRUGGLE = new MovementData("struggle", "Struggle",
            PokemonType.NORMAL, MoveClass.PHYSICAL, 50, null, 1, 0, Target.FOE,
            List.of(new MoveEffect.Recoil(0.25)));

    private enum Kind { SWITCH, MOVE, RECHARGE }

    // index: posición del Pokémon al que se cambia (SWITCH) o del movimiento (MOVE); -1 en RECHARGE
    private record TurnAction(PlayerSlot slot, Kind kind, int index, int priority, int speed, int tieBreak) {}

    // Datos compartidos por todas las piezas de la ejecución de UN movimiento
    private static final class MoveContext {
        final BattleSession session;
        final PlayerSlot userSlot;
        final PlayerSlot foeSlot;
        final BattlePokemon user;
        final BattlePokemon foe;
        final MovementData move;
        final boolean struggle;
        final Set<PlayerSlot> acted;
        int damageDealt = 0;

        MoveContext(BattleSession session, PlayerSlot userSlot, MovementData move, boolean struggle, Set<PlayerSlot> acted) {
            this.session = session;
            this.userSlot = userSlot;
            this.foeSlot = userSlot.opposite();
            this.user = session.side(userSlot).getActive();
            this.foe = session.side(userSlot.opposite()).getActive();
            this.move = move;
            this.struggle = struggle;
            this.acted = acted;
        }

        Random rng() { return session.getRng(); }
        boolean targetsSelf() { return move.getTarget() == Target.SELF; }
    }

    // =====================================================================
    //  API pública (la usa BattleService)
    // =====================================================================

    // Prepara el combate: líderes en campo y turno 1
    public void start(BattleSession session) {
        session.emit(new BattleEvent.BattleStarted(
                session.side(PlayerSlot.P1).getPlayerId(),
                session.side(PlayerSlot.P2).getPlayerId()));

        for (PlayerSlot slot : PlayerSlot.values()) {
            BattlePokemon lead = session.side(slot).getActive();
            session.emit(new BattleEvent.SwitchedIn(slot, lead.getSpecies().getId(),
                    lead.getSpecies().getName(), lead.getHpPercent()));
        }

        session.setPhase(BattlePhase.WAITING_ACTIONS);
        session.emit(new BattleEvent.TurnStarted(session.getTurn()));
    }

    // Comprueba que la acción es LEGAL para ese bando en la fase actual (400 si no).
    // Que el turno, la fase y "ya enviada" sean correctos lo comprueba BattleService (409).
    public void validateAction(BattleSession session, PlayerSlot slot, BattleAction action) {
        BattleSide side = session.side(slot);

        switch (action) {
            case BattleAction.UseMove move -> {
                if (session.getPhase() != BattlePhase.WAITING_ACTIONS) {
                    throw new InvalidBattleActionException("Ahora debes elegir un Pokémon para sustituir al debilitado");
                }
                List<PokemonMovement> moves = side.getActive().getMoves();
                int idx = move.moveSlot();
                if (idx < 0 || idx >= moves.size()) {
                    throw new InvalidBattleActionException("El movimiento " + idx + " no existe");
                }
                // Si TODOS los movimientos están a 0 PP se permite cualquiera (se usará Struggle)
                if (moves.get(idx).getRemainingPP() <= 0 && hasAnyPp(moves)) {
                    throw new InvalidBattleActionException("Ese movimiento no tiene PP");
                }
            }
            case BattleAction.Switch change -> {
                if (!side.canSwitchTo(change.teamIndex())) {
                    throw new InvalidBattleActionException(
                            "No puedes cambiar al Pokémon " + change.teamIndex()
                                    + " (no existe, ya está en combate o está debilitado)");
                }
            }
        }
    }

    // Resuelve UN paso: el turno completo (WAITING_ACTIONS) o los cambios forzosos (WAITING_SWITCH).
    // Precondición: session.readyToResolve(). Consume las acciones pendientes, emite eventos y deja la sesión
    // en la fase siguiente (o FINISHED).
    public void resolve(BattleSession session) {
        switch (session.getPhase()) {
            case WAITING_ACTIONS -> resolveTurn(session);
            case WAITING_SWITCH -> resolveForcedSwitches(session);
            case FINISHED -> throw new IllegalStateException("El combate ya ha terminado");
        }
    }

    // =====================================================================
    //  Turno completo
    // =====================================================================

    private void resolveTurn(BattleSession s) {
        List<TurnAction> actions = buildActions(s);
        Set<PlayerSlot> acted = EnumSet.noneOf(PlayerSlot.class);

        for (TurnAction a : actions) {
            if (s.getPhase() == BattlePhase.FINISHED) return;

            if (a.kind() == Kind.SWITCH) {
                acted.add(a.slot());
                performSwitch(s, a.slot(), a.index());
                continue;
            }

            BattlePokemon actor = s.side(a.slot()).getActive();
            if (actor.isFainted()) continue;   // se debilitó antes de poder actuar
            acted.add(a.slot());

            if (a.kind() == Kind.RECHARGE) {
                actor.setMustRecharge(false);
                s.emit(new BattleEvent.CannotMove(a.slot(), CannotMoveReason.RECHARGE));
            } else {
                executeMove(s, a.slot(), a.index(), acted);
            }

            if (checkEnd(s)) return;
        }

        if (endOfTurn(s)) return;

        // ¿Algún activo debilitado con banquillo? -> fase de cambio forzoso. Si no, siguiente turno.
        boolean switchNeeded = false;
        for (PlayerSlot slot : PlayerSlot.values()) {
            if (s.side(slot).getActive().isFainted()) {
                s.emit(new BattleEvent.SwitchRequired(slot));
                switchNeeded = true;
            }
        }
        if (switchNeeded) {
            s.setPhase(BattlePhase.WAITING_SWITCH);
        } else {
            startNextTurn(s);
        }
    }

    private void resolveForcedSwitches(BattleSession s) {
        for (PlayerSlot slot : PlayerSlot.values()) {
            BattleSide side = s.side(slot);
            if (side.getPendingAction() instanceof BattleAction.Switch sw) {
                performSwitch(s, slot, sw.teamIndex());
            }
            side.clearPendingAction();
        }
        startNextTurn(s);
    }

    private void startNextTurn(BattleSession s) {
        s.setPhase(BattlePhase.WAITING_ACTIONS);
        s.nextTurn();
        s.emit(new BattleEvent.TurnStarted(s.getTurn()));
    }

    // Construye y ORDENA las acciones del turno: cambios primero, luego prioridad del movimiento,
    // luego velocidad, y los empates a suertes. Consume las acciones pendientes.
    private List<TurnAction> buildActions(BattleSession s) {
        List<TurnAction> actions = new ArrayList<>();

        for (PlayerSlot slot : PlayerSlot.values()) {
            BattleSide side = s.side(slot);
            BattlePokemon active = side.getActive();
            BattleAction pending = side.getPendingAction();
            int speed = effectiveSpeed(active);
            int tie = s.getRng().nextInt();

            if (pending == null) {
                // Acción forzosa: recarga o continuar un movimiento de carga
                if (active.isMustRecharge()) {
                    actions.add(new TurnAction(slot, Kind.RECHARGE, -1, 0, speed, tie));
                } else if (active.isCharging()) {
                    int idx = active.getChargingMoveSlot();
                    actions.add(new TurnAction(slot, Kind.MOVE, idx, movePriority(active, idx), speed, tie));
                } else {
                    throw new IllegalStateException("Falta la acción de " + slot);
                }
            } else {
                switch (pending) {
                    case BattleAction.UseMove m ->
                            actions.add(new TurnAction(slot, Kind.MOVE, m.moveSlot(), movePriority(active, m.moveSlot()), speed, tie));
                    case BattleAction.Switch sw ->
                            actions.add(new TurnAction(slot, Kind.SWITCH, sw.teamIndex(), 0, speed, tie));
                }
            }
            side.clearPendingAction();
        }

        actions.sort((a, b) -> {
            boolean sa = a.kind() == Kind.SWITCH;
            boolean sb = b.kind() == Kind.SWITCH;
            if (sa != sb) return sa ? -1 : 1;
            if (a.priority() != b.priority()) return Integer.compare(b.priority(), a.priority());
            if (a.speed() != b.speed()) return Integer.compare(b.speed(), a.speed());
            return Integer.compare(a.tieBreak(), b.tieBreak());
        });
        return actions;
    }

    private static int movePriority(BattlePokemon p, int moveIdx) {
        PokemonMovement pm = p.getMoves().get(moveIdx);
        return pm.getRemainingPP() <= 0 && !p.isCharging() ? 0 : pm.getMovementData().getPriority();
    }

    private void performSwitch(BattleSession s, PlayerSlot slot, int index) {
        BattleSide side = s.side(slot);
        if (!side.canSwitchTo(index)) {
            throw new IllegalStateException("Cambio ilegal a " + index + " para " + slot);
        }
        BattlePokemon old = side.getActive();
        old.onSwitchOut();
        if (old.getStatus() == PrimaryStatusType.TOXIC) old.setStatusCounter(0);   // Toxic se reinicia al salir

        side.setActiveIndex(index);
        BattlePokemon in = side.getActive();
        s.emit(new BattleEvent.SwitchedIn(slot, in.getSpecies().getId(), in.getSpecies().getName(), in.getHpPercent()));
    }

    // =====================================================================
    //  Ejecución de un movimiento
    // =====================================================================

    private void executeMove(BattleSession s, PlayerSlot slot, int requestedSlot, Set<PlayerSlot> acted) {
        BattlePokemon user = s.side(slot).getActive();
        boolean continuingCharge = user.isCharging();
        int moveIdx = continuingCharge ? user.getChargingMoveSlot() : requestedSlot;

        // 1. ¿Puede actuar? (sueño, hielo, retroceso, confusión, parálisis)
        if (!canMove(s, slot, user)) {
            user.setChargingMoveSlot(-1);   // si estaba cargando, pierde la carga
            return;
        }

        // 2. Qué movimiento se usa realmente
        PokemonMovement pm = user.getMoves().get(moveIdx);
        MovementData md;
        boolean struggle = false;
        if (continuingCharge) {
            md = pm.getMovementData();
            user.setChargingMoveSlot(-1);
        } else if (pm.getRemainingPP() <= 0) {
            md = STRUGGLE;
            struggle = true;
        } else {
            md = pm.getMovementData();
        }

        // 3. Primer turno de un movimiento de carga: gasta PP, se prepara y termina
        if (!continuingCharge && !struggle && findEffect(md, MoveEffect.Charge.class) != null) {
            deductPp(pm);
            user.setChargingMoveSlot(moveIdx);
            s.emit(new BattleEvent.Charging(slot, md.getId()));
            return;
        }

        if (!continuingCharge && !struggle) deductPp(pm);
        s.emit(new BattleEvent.MoveUsed(slot, md.getId(), md.getName()));

        // 4. El movimiento en sí
        MoveContext c = new MoveContext(s, slot, md, struggle, acted);
        boolean landed = performMove(c);

        // 5. Consecuencias que dependen del movimiento, no de su resultado
        if (landed && findEffect(md, MoveEffect.Recharge.class) != null && !user.isFainted()) {
            user.setMustRecharge(true);
        }
        if (findEffect(md, MoveEffect.SelfFaint.class) != null && !user.isFainted()) {
            dealDamage(s, slot, user.getMaxHp(), DamageCause.RECOIL);
        }
    }

    // Devuelve true si el movimiento "conectó" (para daño: hizo contacto con efecto; para estado: algo se aplicó)
    private boolean performMove(MoveContext c) {
        BattleSession s = c.session;
        MovementData md = c.move;
        boolean targetsFoe = md.getTarget() == Target.FOE;

        // Precisión (null = no falla nunca). Los movimientos sobre uno mismo o el campo no fallan.
        Integer accuracy = md.getAccuracy();
        if (targetsFoe && accuracy != null && c.rng().nextInt(100) >= accuracy) {
            s.emit(new BattleEvent.MoveMissed(c.userSlot));
            return false;
        }

        if (md.getCategory() == MoveClass.STATUS) {
            // Onda Trueno y similares: los de tipo Eléctrico respetan la inmunidad de tipo (Tierra)
            if (targetsFoe && md.getType() == PokemonType.ELECTRIC
                    && TypeChart.effectiveness(PokemonType.ELECTRIC, c.foe.getTypes()) == 0) {
                s.emit(new BattleEvent.MoveEffectiveness(c.foeSlot, EffectivenessLevel.NO_EFFECT));
                return false;
            }
            boolean applied = applyEffects(c);
            if (!applied) s.emit(new BattleEvent.MoveFailed(c.userSlot));
            return applied;
        }
        return performDamagingMove(c);
    }

    private boolean performDamagingMove(MoveContext c) {
        BattleSession s = c.session;
        MovementData md = c.move;
        BattleSide foeSide = s.side(c.foeSlot);

        MoveEffect.Ohko ohko = findEffect(md, MoveEffect.Ohko.class);
        MoveEffect.FixedDamage fixed = findEffect(md, MoveEffect.FixedDamage.class);

        double effectiveness = c.struggle ? 1.0 : TypeChart.effectiveness(md.getType(), c.foe.getTypes());
        List<PokemonType> immuneTypes = ohko != null ? ohko.immuneTypes() : (fixed != null ? fixed.immuneTypes() : null);
        if (effectiveness == 0 || isImmune(c.foe, immuneTypes)) {
            s.emit(new BattleEvent.MoveEffectiveness(c.foeSlot, EffectivenessLevel.NO_EFFECT));
            return false;
        }

        if (ohko != null) {
            // K.O. de un golpe: la precisión del movimiento ya se ha comprobado antes
            c.damageDealt = dealDamage(s, c.foeSlot, c.foe.getCurrentHp(), DamageCause.MOVE);

        } else if (fixed != null) {
            int amount = "level".equalsIgnoreCase(fixed.value().trim()) ? LEVEL : Integer.parseInt(fixed.value().trim());
            c.damageDealt = dealDamage(s, c.foeSlot, amount, DamageCause.MOVE);

        } else {
            Integer power = md.getPower();
            if (power == null) {
                s.emit(new BattleEvent.MoveFailed(c.userSlot));
                return false;
            }
            if (effectiveness > 1) {
                s.emit(new BattleEvent.MoveEffectiveness(c.foeSlot, EffectivenessLevel.SUPER_EFFECTIVE));
            } else if (effectiveness < 1) {
                s.emit(new BattleEvent.MoveEffectiveness(c.foeSlot, EffectivenessLevel.NOT_VERY_EFFECTIVE));
            }

            MoveEffect.MultiHit multi = findEffect(md, MoveEffect.MultiHit.class);
            int hits = multi == null ? 1 : rollHits(c.rng(), multi);
            int critStage = findEffect(md, MoveEffect.HighCrit.class) != null ? 1 : 0;

            int landedHits = 0;
            for (int i = 0; i < hits && !c.foe.isFainted(); i++) {
                boolean crit = rollCrit(c.rng(), critStage);
                if (crit) s.emit(new BattleEvent.CriticalHit(c.foeSlot));
                int damage = calculateDamage(c.rng(), c.user, c.foe, md, c.struggle, effectiveness, crit, foeSide, power);
                c.damageDealt += dealDamage(s, c.foeSlot, damage, DamageCause.MOVE);
                landedHits++;
            }
            if (multi != null) s.emit(new BattleEvent.MultiHitCount(landedHits));
        }

        // Los movimientos de tipo Fuego descongelan al objetivo
        if (md.getType() == PokemonType.FIRE && !c.foe.isFainted() && c.foe.getStatus() == PrimaryStatusType.FREEZE) {
            cureStatus(s, c.foeSlot, c.foe);
        }

        applyEffects(c);
        return true;
    }

    // ---------------------------------------------------------------------
    //  Efectos (los "secundarios" y los de movimientos de estado)
    // ---------------------------------------------------------------------

    // Devuelve true si algún efecto llegó a aplicarse (se usa para marcar fallos en movimientos de estado)
    private boolean applyEffects(MoveContext c) {
        boolean applied = false;
        for (MoveEffect effect : c.move.getEffects()) {
            switch (effect) {
                case MoveEffect.StatChange e -> applied |= applyStatChange(c, e);
                case MoveEffect.PrimaryStatus e -> applied |= applyPrimaryStatus(c, e);
                case MoveEffect.VolatileStatus e -> applied |= applyVolatileStatus(c, e);
                case MoveEffect.Flinch e -> applied |= applyFlinch(c, e);
                case MoveEffect.Recoil e -> applied |= applyRecoil(c, e);
                case MoveEffect.Drain e -> applied |= applyDrain(c, e);
                case MoveEffect.Heal e -> applied |= applyHeal(c, e);
                case MoveEffect.SideCondition e -> applied |= applySideCondition(c, e);
                // Estos efectos no se "aplican" después: modifican cómo se ejecuta el movimiento
                // y ya se han tratado en executeMove / performDamagingMove
                case MoveEffect.MultiHit e -> { }
                case MoveEffect.HighCrit e -> { }
                case MoveEffect.Charge e -> { }
                case MoveEffect.Recharge e -> { }
                case MoveEffect.SelfFaint e -> { }
                case MoveEffect.FixedDamage e -> { }
                case MoveEffect.Ohko e -> { }
                default -> throw new IllegalStateException("Efecto sin implementar: " + effect);
            }
        }
        return applied;
    }

    private boolean applyStatChange(MoveContext c, MoveEffect.StatChange e) {
        if (e.stat() == StatType.HP) return false;
        boolean onSelf = e.target() == Target.SELF;
        PlayerSlot slot = onSelf ? c.userSlot : c.foeSlot;
        BattlePokemon target = onSelf ? c.user : c.foe;
        if (target.isFainted() || !rollChance(c.rng(), e.chance())) return false;

        int delta = target.changeStage(e.stat(), e.stages());
        if (delta == 0) return false;
        c.session.emit(new BattleEvent.StatChanged(slot, e.stat(), delta));
        return true;
    }

    private boolean applyPrimaryStatus(MoveContext c, MoveEffect.PrimaryStatus e) {
        PlayerSlot slot = c.targetsSelf() ? c.userSlot : c.foeSlot;
        BattlePokemon target = c.targetsSelf() ? c.user : c.foe;
        if (target.isFainted() || !rollChance(c.rng(), e.chance())) return false;
        return inflictStatus(c.session, slot, target, e.status(), e.immuneTypes());
    }

    private boolean inflictStatus(BattleSession s, PlayerSlot slot, BattlePokemon target,
                                  PrimaryStatusType status, @Nullable List<PokemonType> moveImmunities) {
        if (target.getStatus() != null) return false;
        if (isImmune(target, moveImmunities) || isImmune(target, innateImmunities(status))) return false;

        target.setStatus(status);
        // SLEEP: nº de turnos que no podrá moverse (1-3). TOXIC: arranca en 0 y sube cada turno.
        target.setStatusCounter(status == PrimaryStatusType.SLEEP ? 1 + s.getRng().nextInt(3) : 0);
        s.emit(new BattleEvent.StatusInflicted(slot, status));
        return true;
    }

    // Inmunidades "de siempre" de cada estado, además de las que indique el propio movimiento
    private static List<PokemonType> innateImmunities(PrimaryStatusType status) {
        return switch (status) {
            case BURN -> List.of(PokemonType.FIRE);
            case FREEZE -> List.of(PokemonType.ICE);
            case PARALYSIS -> List.of(PokemonType.ELECTRIC);
            case POISON, TOXIC -> List.of(PokemonType.POISON);
            case SLEEP -> List.of();
        };
    }

    private boolean applyVolatileStatus(MoveContext c, MoveEffect.VolatileStatus e) {
        PlayerSlot slot = c.targetsSelf() ? c.userSlot : c.foeSlot;
        BattlePokemon target = c.targetsSelf() ? c.user : c.foe;
        if (target.isFainted() || !rollChance(c.rng(), e.chance())) return false;
        if (target.hasVolatile(e.status())) return false;

        if (e.status() == VolatileStatusType.LEECH_SEED
                && (isImmune(target, List.of(PokemonType.GRASS)) || isImmune(target, e.immuneTypes()))) {
            return false;
        }
        if (e.status() == VolatileStatusType.CONFUSION && isImmune(target, e.immuneTypes())) return false;

        target.addVolatile(e.status());
        if (e.status() == VolatileStatusType.CONFUSION) target.setConfusionTurns(2 + c.rng().nextInt(4)); // 2-5
        c.session.emit(new BattleEvent.VolatileStarted(slot, e.status()));
        return true;
    }

    // Solo funciona si el objetivo todavía no ha actuado este turno
    private boolean applyFlinch(MoveContext c, MoveEffect.Flinch e) {
        if (c.foe.isFainted() || c.acted.contains(c.foeSlot) || !rollChance(c.rng(), e.chance())) return false;
        c.foe.setFlinched(true);
        return true;
    }

    private boolean applyRecoil(MoveContext c, MoveEffect.Recoil e) {
        if (c.user.isFainted()) return false;
        int base = c.struggle ? c.user.getMaxHp() : c.damageDealt;   // Struggle: fracción del HP máximo
        if (base <= 0) return false;
        int recoil = Math.max(1, (int) Math.round(base * e.fraction()));
        dealDamage(c.session, c.userSlot, recoil, DamageCause.RECOIL);
        return true;
    }

    private boolean applyDrain(MoveContext c, MoveEffect.Drain e) {
        if (c.damageDealt <= 0 || c.user.isFainted()) return false;
        int amount = Math.max(1, (int) Math.round(c.damageDealt * e.fraction()));
        return heal(c.session, c.userSlot, amount, HealCause.DRAIN) > 0;
    }

    private boolean applyHeal(MoveContext c, MoveEffect.Heal e) {
        if (c.user.isFainted()) return false;
        int amount = (int) (c.user.getMaxHp() * e.fraction());
        return heal(c.session, c.userSlot, amount, HealCause.MOVE) > 0;
    }

    private boolean applySideCondition(MoveContext c, MoveEffect.SideCondition e) {
        PlayerSlot slot = c.move.getTarget() == Target.FOE_SIDE ? c.foeSlot : c.userSlot;
        Map<SideConditionType, Integer> conditions = c.session.side(slot).getConditions();
        if (conditions.containsKey(e.condition())) return false;
        conditions.put(e.condition(), e.duration());
        c.session.emit(new BattleEvent.SideConditionStarted(slot, e.condition()));
        return true;
    }

    // ---------------------------------------------------------------------
    //  ¿Puede moverse? (orden de comprobación como en los juegos)
    // ---------------------------------------------------------------------

    private boolean canMove(BattleSession s, PlayerSlot slot, BattlePokemon p) {
        Random rng = s.getRng();

        // Sueño / hielo
        if (p.getStatus() == PrimaryStatusType.SLEEP) {
            if (p.getStatusCounter() > 0) {
                p.setStatusCounter(p.getStatusCounter() - 1);
                s.emit(new BattleEvent.CannotMove(slot, CannotMoveReason.SLEEP));
                return false;
            }
            cureStatus(s, slot, p);   // se despierta y actúa este turno
        } else if (p.getStatus() == PrimaryStatusType.FREEZE) {
            if (rng.nextInt(100) < 20) {
                cureStatus(s, slot, p);
            } else {
                s.emit(new BattleEvent.CannotMove(slot, CannotMoveReason.FREEZE));
                return false;
            }
        }

        // Retroceso
        if (p.isFlinched()) {
            s.emit(new BattleEvent.CannotMove(slot, CannotMoveReason.FLINCH));
            return false;
        }

        // Confusión: dura 2-5 intentos; mientras dura, 1/3 de golpearse a sí mismo
        if (p.hasVolatile(VolatileStatusType.CONFUSION)) {
            int left = p.getConfusionTurns() - 1;
            p.setConfusionTurns(left);
            if (left <= 0) {
                p.removeVolatile(VolatileStatusType.CONFUSION);
                s.emit(new BattleEvent.VolatileEnded(slot, VolatileStatusType.CONFUSION));
            } else if (rng.nextInt(100) < 33) {
                dealDamage(s, slot, confusionDamage(rng, p), DamageCause.CONFUSION);
                return false;
            }
        }

        // Parálisis: 25 % de no poder moverse
        if (p.getStatus() == PrimaryStatusType.PARALYSIS && rng.nextInt(100) < 25) {
            s.emit(new BattleEvent.CannotMove(slot, CannotMoveReason.PARALYSIS));
            return false;
        }
        return true;
    }

    // =====================================================================
    //  Fin de turno
    // =====================================================================

    // Devuelve true si el combate ha terminado durante los efectos de fin de turno
    private boolean endOfTurn(BattleSession s) {
        List<PlayerSlot> order = speedOrder(s);

        // 1. Drenadoras
        for (PlayerSlot slot : order) {
            BattlePokemon p = s.side(slot).getActive();
            if (!p.isFainted() && p.hasVolatile(VolatileStatusType.LEECH_SEED)) {
                int real = dealDamage(s, slot, Math.max(1, p.getMaxHp() / 8), DamageCause.LEECH_SEED);
                if (!s.side(slot.opposite()).getActive().isFainted()) {
                    heal(s, slot.opposite(), real, HealCause.LEECH_SEED);
                }
            }
            if (checkEnd(s)) return true;
        }

        // 2. Daño por estado (quemadura, veneno, tóxico)
        for (PlayerSlot slot : order) {
            BattlePokemon p = s.side(slot).getActive();
            PrimaryStatusType status = p.getStatus();
            if (!p.isFainted() && status != null) {
                switch (status) {
                    case BURN -> dealDamage(s, slot, Math.max(1, p.getMaxHp() / 16), DamageCause.BURN);
                    case POISON -> dealDamage(s, slot, Math.max(1, p.getMaxHp() / 8), DamageCause.POISON);
                    case TOXIC -> {
                        p.setStatusCounter(Math.min(15, p.getStatusCounter() + 1));
                        dealDamage(s, slot, Math.max(1, p.getMaxHp() * p.getStatusCounter() / 16), DamageCause.TOXIC);
                    }
                    default -> { }
                }
            }
            if (checkEnd(s)) return true;
        }

        // 3. Pantallas: descuentan un turno y caducan
        for (PlayerSlot slot : PlayerSlot.values()) {
            Iterator<Map.Entry<SideConditionType, Integer>> it = s.side(slot).getConditions().entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<SideConditionType, Integer> entry = it.next();
                SideConditionType condition = entry.getKey();   // leer la clave ANTES de remove()
                int left = entry.getValue() - 1;
                if (left <= 0) {
                    it.remove();
                    s.emit(new BattleEvent.SideConditionEnded(slot, condition));
                } else {
                    entry.setValue(left);
                }
            }
        }

        // 4. El retroceso solo dura el turno en que se produce
        for (PlayerSlot slot : PlayerSlot.values()) {
            s.side(slot).getActive().setFlinched(false);
        }
        return false;
    }

    // =====================================================================
    //  Utilidades de cálculo
    // =====================================================================

    // Daño de un golpe (fórmula de la última generación, truncando en cada paso como el juego)
    private static int calculateDamage(Random rng, BattlePokemon user, BattlePokemon foe, MovementData md,
                                       boolean struggle, double effectiveness, boolean crit,
                                       BattleSide foeSide, int power) {
        boolean physical = md.getCategory() == MoveClass.PHYSICAL;
        StatType atkStat = physical ? StatType.ATK : StatType.SPA;
        StatType defStat = physical ? StatType.DEF : StatType.SPD;

        // Un crítico ignora las bajadas de ataque del atacante y las subidas de defensa del objetivo
        int atkStage = user.getStage(atkStat);
        int defStage = foe.getStage(defStat);
        if (crit && atkStage < 0) atkStage = 0;
        if (crit && defStage > 0) defStage = 0;

        int attack = Math.max(1, applyStage(baseStat(user, atkStat), atkStage));
        int defense = Math.max(1, applyStage(baseStat(foe, defStat), defStage));

        int damage = (2 * LEVEL / 5 + 2) * power * attack / defense / 50 + 2;
        if (crit) damage = damage * 3 / 2;                                   // crítico x1.5
        damage = damage * (85 + rng.nextInt(16)) / 100;                      // aleatorio 85-100 %
        if (!struggle && user.getTypes().contains(md.getType())) {
            damage = damage * 3 / 2;                                         // STAB x1.5
        }
        damage = (int) (damage * effectiveness);                             // efectividad de tipos
        if (user.getStatus() == PrimaryStatusType.BURN && physical) damage /= 2;   // quemadura
        if (!crit) {                                                         // pantallas (los críticos las ignoran)
            SideConditionType screen = physical ? SideConditionType.REFLECT : SideConditionType.LIGHT_SCREEN;
            if (foeSide.getConditions().containsKey(screen)) damage /= 2;
        }
        return Math.max(1, damage);
    }

    // Golpe de confusión: potencia 40, sin tipo, sin crítico, con la aleatoriedad habitual
    private static int confusionDamage(Random rng, BattlePokemon p) {
        int attack = Math.max(1, applyStage(baseStat(p, StatType.ATK), p.getStage(StatType.ATK)));
        int defense = Math.max(1, applyStage(baseStat(p, StatType.DEF), p.getStage(StatType.DEF)));
        int damage = (2 * LEVEL / 5 + 2) * 40 * attack / defense / 50 + 2;
        damage = damage * (85 + rng.nextInt(16)) / 100;
        return Math.max(1, damage);
    }

    // Niveles de estadística: +n -> (2+n)/2 ; -n -> 2/(2+n)
    private static int applyStage(int stat, int stage) {
        return stage >= 0 ? stat * (2 + stage) / 2 : stat * 2 / (2 - stage);
    }

    private static int baseStat(BattlePokemon p, StatType type) {
        PokemonStats st = p.getStats();
        return switch (type) {
            case HP -> st.hp();
            case ATK -> st.atk();
            case DEF -> st.def();
            case SPA -> st.spa();
            case SPD -> st.spd();
            case SPE -> st.spe();
        };
    }

    // Velocidad real: con sus niveles y la parálisis (a la mitad)
    private static int effectiveSpeed(BattlePokemon p) {
        int speed = applyStage(p.getStats().spe(), p.getStage(StatType.SPE));
        return p.getStatus() == PrimaryStatusType.PARALYSIS ? speed / 2 : speed;
    }

    // Orden de los bandos por velocidad (el más rápido primero; empate a suertes)
    private static List<PlayerSlot> speedOrder(BattleSession s) {
        int speed1 = effectiveSpeed(s.side(PlayerSlot.P1).getActive());
        int speed2 = effectiveSpeed(s.side(PlayerSlot.P2).getActive());
        boolean p1First = speed1 != speed2 ? speed1 > speed2 : s.getRng().nextBoolean();
        return p1First ? List.of(PlayerSlot.P1, PlayerSlot.P2) : List.of(PlayerSlot.P2, PlayerSlot.P1);
    }

    // Crítico: nivel 0 -> 1/24 ; nivel 1 (alto ratio de crítico) -> 1/8
    private static boolean rollCrit(Random rng, int critStage) {
        return switch (critStage) {
            case 0 -> rng.nextInt(24) == 0;
            case 1 -> rng.nextInt(8) == 0;
            case 2 -> rng.nextInt(2) == 0;
            default -> true;
        };
    }

    // Golpes múltiples: 2-5 golpes con las probabilidades de los juegos (35/35/15/15 %)
    private static int rollHits(Random rng, MoveEffect.MultiHit multi) {
        if (multi.minHits() == 2 && multi.maxHits() == 5) {
            int r = rng.nextInt(100);
            return r < 35 ? 2 : r < 70 ? 3 : r < 85 ? 4 : 5;
        }
        return multi.minHits() + rng.nextInt(multi.maxHits() - multi.minHits() + 1);
    }

    // chance en porcentaje; 100 (o más) no consume aleatoriedad
    private static boolean rollChance(Random rng, int chance) {
        return chance >= 100 || rng.nextInt(100) < chance;
    }

    private static boolean isImmune(BattlePokemon p, @Nullable List<PokemonType> types) {
        if (types == null) return false;
        for (PokemonType t : p.getTypes()) {
            if (types.contains(t)) return true;
        }
        return false;
    }

    private static <T extends MoveEffect> @Nullable T findEffect(MovementData md, Class<T> type) {
        for (MoveEffect e : md.getEffects()) {
            if (type.isInstance(e)) return type.cast(e);
        }
        return null;
    }

    private static boolean hasAnyPp(List<PokemonMovement> moves) {
        for (PokemonMovement m : moves) {
            if (m.getRemainingPP() > 0) return true;
        }
        return false;
    }

    private static void deductPp(PokemonMovement pm) {
        pm.setRemainingPP(Math.max(0, pm.getRemainingPP() - 1));
    }

    // =====================================================================
    //  Cambios de estado con su evento
    // =====================================================================

    // Aplica daño y emite Damaged (+ Fainted si cae). Devuelve el daño REAL (recortado al HP restante).
    private static int dealDamage(BattleSession s, PlayerSlot slot, int amount, DamageCause cause) {
        BattlePokemon p = s.side(slot).getActive();
        if (p.isFainted()) return 0;
        int real = p.applyDamage(amount);
        s.emit(new BattleEvent.Damaged(slot, p.getHpPercent(), cause));
        if (p.isFainted()) s.emit(new BattleEvent.Fainted(slot));
        return real;
    }

    private static int heal(BattleSession s, PlayerSlot slot, int amount, HealCause cause) {
        BattlePokemon p = s.side(slot).getActive();
        if (p.isFainted()) return 0;
        int real = p.heal(amount);
        if (real > 0) s.emit(new BattleEvent.Healed(slot, p.getHpPercent(), cause));
        return real;
    }

    private static void cureStatus(BattleSession s, PlayerSlot slot, BattlePokemon p) {
        PrimaryStatusType old = p.getStatus();
        if (old == null) return;
        p.setStatus(null);
        p.setStatusCounter(0);
        s.emit(new BattleEvent.StatusCured(slot, old));
    }

    // ¿Ha terminado el combate? (si alguien se queda sin Pokémon). Ambos a la vez = empate (ganador null).
    private static boolean checkEnd(BattleSession s) {
        if (s.getPhase() == BattlePhase.FINISHED) return true;
        boolean p1Out = s.side(PlayerSlot.P1).isDefeated();
        boolean p2Out = s.side(PlayerSlot.P2).isDefeated();
        if (p1Out && p2Out) {
            s.finish(null, EndReason.ALL_FAINTED);
            return true;
        }
        if (p1Out || p2Out) {
            s.finish(p1Out ? PlayerSlot.P2 : PlayerSlot.P1, EndReason.ALL_FAINTED);
            return true;
        }
        return false;
    }
}
