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
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Foto del combate DESDE LA PERSPECTIVA de un jugador:
//  - de su propio bando ve todito (equipo completo, HP exacto, movimientos y PP)
//  - del rival solo ve lo público (Pokémon activo con HP en %, cuántos le quedan, pantallas)
// Nunca se serializa la sesión directamente: así no se filtra información oculta.
@Schema(description = "Vista completa del estado actual de un combate desde la perspectiva del jugador autenticado")
public record BattleView(
        @Schema(description = "UUID del combate", example = "f1e2d3c4-b5a6-4789-9012-3456789abcde")
        UUID battleId,
        @Schema(description = "Fase actual del combate", example = "waiting-actions")
        BattlePhase phase,
        @Schema(description = "Turno actual", example = "1")
        int turn,
        @Schema(description = "Última secuencia de evento generada (para iniciar polling con `after`)", example = "4")
        int lastSeq,
        @Schema(description = "Slot asignado al jugador autenticado (`p1` o `p2`)", example = "p1")
        PlayerSlot you,
        @Schema(description = "Indica si debes enviar una acción en este momento", example = "true")
        boolean actionRequired,        // ¿tienes que enviar una acción ahora?
        @Schema(description = "Indica si ya enviaste tu acción y estás esperando al rival", example = "false")
        boolean waitingForOpponent,    // ya enviaste la tuya y falta el rival
        @Schema(description = "Slot del ganador cuando el combate ha finalizado (null si sigue activo o empate)", nullable = true)
        @Nullable PlayerSlot winner,
        @Schema(description = "Información completa de tu propio bando")
        OwnSide own,
        @Schema(description = "Información pública visible del bando rival")
        OpponentSide opponent
) {
    @Schema(description = "Modificador temporal de una estadística en combate (-6 a +6)")
    public record StatStage(
            @Schema(description = "Estadística modificada", example = "atk")
            StatType stat,
            @Schema(description = "Niveles acumulados (-6 a +6)", example = "2")
            int stages
    ) {}

    @Schema(description = "Movimiento disponible de un Pokémon propio con sus PP actuales")
    public record MoveView(
            @Schema(description = "Identificador del movimiento", example = "thunderbolt")
            String id,
            @Schema(description = "Nombre del movimiento", example = "Thunderbolt")
            String name,
            @Schema(description = "Tipo elemental", example = "electric")
            PokemonType type,
            @Schema(description = "Categoría", example = "special")
            MoveClass category,
            @Schema(description = "Potencia base", example = "90", nullable = true)
            @Nullable Integer power,
            @Schema(description = "PP restantes", example = "14")
            int pp,
            @Schema(description = "PP máximos", example = "15")
            int maxPp
    ) {}

    @Schema(description = "Estado detallado de un Pokémon propio en combate")
    public record OwnPokemon(
            @Schema(description = "Identificador de la especie", example = "pikachu")
            String speciesId,
            @Schema(description = "Nombre de la especie", example = "Pikachu")
            String name,
            @Schema(description = "Tipos elementales del Pokémon")
            List<PokemonType> types,
            @Schema(description = "HP actuales exactos", example = "110")
            int hp,
            @Schema(description = "HP máximos", example = "110")
            int maxHp,
            @Schema(description = "Estado primario activo (quemado, paralizado, etc.), si tiene", nullable = true)
            @Nullable PrimaryStatusType status,
            @Schema(description = "Modificadores de estadísticas distintos de 0")
            List<StatStage> stages,
            @Schema(description = "Estados volátiles activos (confusión, drenadoras, etc.)")
            List<VolatileStatusType> volatileStatuses,
            @Schema(description = "Indica si es el Pokémon actualmente activo en campo", example = "true")
            boolean active,
            @Schema(description = "Indica si el Pokémon está debilitado", example = "false")
            boolean fainted,
            @Schema(description = "Lista de movimientos y PP restantes")
            List<MoveView> moves
    ) {}

    @Schema(description = "Información completa del bando propio")
    public record OwnSide(
            @Schema(description = "Todos los Pokémon del equipo propio")
            List<OwnPokemon> team,
            @Schema(description = "Índice base 0 del Pokémon activo en `team`", example = "0")
            int activeIndex,
            @Schema(description = "Condiciones de campo activas en tu bando (ej. reflect, light-screen)")
            List<SideConditionType> conditions
    ) {}

    @Schema(description = "Información pública del Pokémon activo del rival")
    public record OpponentPokemon(
            @Schema(description = "Identificador de la especie", example = "charizard")
            String speciesId,
            @Schema(description = "Nombre de la especie", example = "Charizard")
            String name,
            @Schema(description = "Tipos elementales del Pokémon")
            List<PokemonType> types,
            @Schema(description = "Porcentaje de HP restante (0..100)", example = "75")
            int hpPercent,
            @Schema(description = "Estado primario visible, si tiene", nullable = true)
            @Nullable PrimaryStatusType status,
            @Schema(description = "Modificadores de estadísticas distintos de 0")
            List<StatStage> stages,
            @Schema(description = "Estados volátiles visibles")
            List<VolatileStatusType> volatileStatuses
    ) {}

    @Schema(description = "Información pública del bando rival")
    public record OpponentSide(
            @Schema(description = "Pokémon activo del rival")
            OpponentPokemon active,
            @Schema(description = "Cantidad de Pokémon del rival que siguen con vida", example = "5")
            int remaining,
            @Schema(description = "Tamaño total del equipo rival", example = "6")
            int teamSize,
            @Schema(description = "Condiciones de campo activas en el bando rival")
            List<SideConditionType> conditions
    ) {}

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
