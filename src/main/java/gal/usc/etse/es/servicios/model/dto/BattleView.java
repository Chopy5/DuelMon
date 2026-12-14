package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.battle.BattlePhase;
import gal.usc.etse.es.servicios.model.battle.BattlePokemon;
import gal.usc.etse.es.servicios.model.battle.BattleSession;
import gal.usc.etse.es.servicios.model.battle.BattleSide;
import gal.usc.etse.es.servicios.model.battle.PlayerSlot;
import gal.usc.etse.es.servicios.model.entity.Move;
import gal.usc.etse.es.servicios.model.entity.PokemonMovement;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.model.enums.PrimaryStatusType;
import gal.usc.etse.es.servicios.model.enums.SideConditionType;
import gal.usc.etse.es.servicios.model.enums.StatType;
import gal.usc.etse.es.servicios.model.enums.VolatileStatusType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Foto del combate DESDE LA PERSPECTIVA de un jugador:
//  - de su propio bando ve todito (equipo completo, HP exacto, movimientos y PP)
//  - del rival solo ve lo público (Pokémon activo con HP en %, cuántos le quedan, pantallas)
// Nunca se serializa la sesión directamente: así no se filtra información oculta.
public record BattleView(
        UUID battleId,
        BattlePhase phase,
        int turn,
        int lastSeq,
        PlayerSlot you,
        boolean actionRequired,        // ¿tienes que enviar una acción ahora?
        boolean waitingForOpponent,    // ya enviaste la tuya y falta el rival
        @Nullable PlayerSlot winner,
        OwnSide own,
        OpponentSide opponent
) {
    public record StatStage(StatType stat, int stages) {}

    public record MoveView(String id, String name, PokemonType type, MoveClass category,
                           @Nullable Integer power, int pp, int maxPp) {}

    public record OwnPokemon(String speciesId, String name, List<PokemonType> types,
                             int hp, int maxHp, @Nullable PrimaryStatusType status,
                             List<StatStage> stages, List<VolatileStatusType> volatileStatuses,
                             boolean active, boolean fainted, List<MoveView> moves) {}

    public record OwnSide(List<OwnPokemon> team, int activeIndex, List<SideConditionType> conditions) {}

    public record OpponentPokemon(String speciesId, String name, List<PokemonType> types,
                                  int hpPercent, @Nullable PrimaryStatusType status,
                                  List<StatStage> stages, List<VolatileStatusType> volatileStatuses) {}

    public record OpponentSide(OpponentPokemon active, int remaining, int teamSize,
                               List<SideConditionType> conditions) {}

    public static BattleView from(BattleSession session, PlayerSlot you) {
        BattleSide mine = session.side(you);
        BattleSide theirs = session.side(you.opposite());

        List<OwnPokemon> team = new ArrayList<>();
        for (int i = 0; i < mine.getTeam().size(); i++) {
            team.add(ownPokemon(mine.getTeam().get(i), i == mine.getActiveIndex()));
        }

        boolean actionRequired = session.isWaitingFor(you);
        boolean waitingForOpponent = !actionRequired && session.isWaitingFor(you.opposite());

        return new BattleView(
                session.getId(),
                session.getPhase(),
                session.getTurn(),
                session.getLastSeq(),  // <-- 2. Pasar aquí
                you,
                actionRequired,
                waitingForOpponent,
                session.getWinner(),
                new OwnSide(team, mine.getActiveIndex(), List.copyOf(mine.getConditions().keySet())),
                new OpponentSide(opponentPokemon(theirs.getActive()), theirs.aliveCount(),
                        theirs.getTeam().size(), List.copyOf(theirs.getConditions().keySet()))
        );
    }

    private static OwnPokemon ownPokemon(BattlePokemon p, boolean active) {
        List<MoveView> moves = new ArrayList<>();
        for (PokemonMovement pm : p.getMoves()) {
            Move md = pm.getMovementData();
            moves.add(new MoveView(md.getId(), md.getName(), md.getType(), md.getCategory(),
                    md.getPower(), pm.getRemainingPP(), md.getPp()));
        }
        return new OwnPokemon(p.getSpecies().getId(), p.getSpecies().getName(), p.getTypes(),
                p.getCurrentHp(), p.getMaxHp(), p.getStatus(), stages(p),
                List.copyOf(p.getVolatileStatuses()), active, p.isFainted(), List.copyOf(moves));
    }

    private static OpponentPokemon opponentPokemon(BattlePokemon p) {
        return new OpponentPokemon(p.getSpecies().getId(), p.getSpecies().getName(), p.getTypes(),
                p.getHpPercent(), p.getStatus(), stages(p), List.copyOf(p.getVolatileStatuses()));
    }

    // Solo los niveles distintos de 0
    private static List<StatStage> stages(BattlePokemon p) {
        List<StatStage> result = new ArrayList<>();
        for (Map.Entry<StatType, Integer> e : p.getStages().entrySet()) {
            if (e.getValue() != 0) result.add(new StatStage(e.getKey(), e.getValue()));
        }
        return List.copyOf(result);
    }
}
