package gal.usc.etse.es.servicios.service.battle;

import gal.usc.etse.es.servicios.model.enums.PokemonType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static gal.usc.etse.es.servicios.model.enums.PokemonType.*;

// Tabla de efectividades (la de la última generación) restringida a los 15 tipos del proyecto
// (sin Siniestro, Acero ni Hada). Lo que no aparece aquí vale x1.
// Es una tabla de datos pura: no depende del motor ni de Spring.
public final class TypeChart {

    private static final Map<PokemonType, Map<PokemonType, Double>> CHART = new EnumMap<>(PokemonType.class);

    private static void row(PokemonType attacker, double multiplier, PokemonType... defenders) {
        Map<PokemonType, Double> row = CHART.computeIfAbsent(attacker, k -> new EnumMap<>(PokemonType.class));
        for (PokemonType defender : defenders) {
            row.put(defender, multiplier);
        }
    }

    static {
        row(NORMAL,   0.5, ROCK);
        row(NORMAL,   0.0, GHOST);

        row(FIRE,     2.0, GRASS, ICE, BUG);
        row(FIRE,     0.5, FIRE, WATER, ROCK, DRAGON);

        row(WATER,    2.0, FIRE, GROUND, ROCK);
        row(WATER,    0.5, WATER, GRASS, DRAGON);

        row(GRASS,    2.0, WATER, GROUND, ROCK);
        row(GRASS,    0.5, FIRE, GRASS, POISON, FLYING, BUG, DRAGON);

        row(ELECTRIC, 2.0, WATER, FLYING);
        row(ELECTRIC, 0.5, ELECTRIC, GRASS, DRAGON);
        row(ELECTRIC, 0.0, GROUND);

        row(ICE,      2.0, GRASS, GROUND, FLYING, DRAGON);
        row(ICE,      0.5, FIRE, WATER, ICE);

        row(FIGHTING, 2.0, NORMAL, ICE, ROCK);
        row(FIGHTING, 0.5, POISON, FLYING, PSYCHIC, BUG);
        row(FIGHTING, 0.0, GHOST);

        row(POISON,   2.0, GRASS);
        row(POISON,   0.5, POISON, GROUND, ROCK, GHOST);

        row(GROUND,   2.0, FIRE, ELECTRIC, POISON, ROCK);
        row(GROUND,   0.5, GRASS, BUG);
        row(GROUND,   0.0, FLYING);

        row(FLYING,   2.0, GRASS, FIGHTING, BUG);
        row(FLYING,   0.5, ELECTRIC, ROCK);

        row(PSYCHIC,  2.0, FIGHTING, POISON);
        row(PSYCHIC,  0.5, PSYCHIC);

        row(BUG,      2.0, GRASS, PSYCHIC);
        row(BUG,      0.5, FIRE, FIGHTING, POISON, FLYING, GHOST);

        row(ROCK,     2.0, FIRE, ICE, FLYING, BUG);
        row(ROCK,     0.5, FIGHTING, GROUND);

        row(GHOST,    2.0, PSYCHIC, GHOST);
        row(GHOST,    0.0, NORMAL);

        row(DRAGON,   2.0, DRAGON);
    }

    private TypeChart() {}

    public static double effectiveness(PokemonType attacker, PokemonType defender) {
        Map<PokemonType, Double> row = CHART.get(attacker);
        return row == null ? 1.0 : row.getOrDefault(defender, 1.0);
    }

    // Multiplicador total contra un Pokémon de 1 o 2 tipos (0, 0.25, 0.5, 1, 2 o 4)
    public static double effectiveness(PokemonType attacker, List<PokemonType> defenderTypes) {
        double result = 1.0;
        for (PokemonType defender : defenderTypes) {
            result *= effectiveness(attacker, defender);
        }
        return result;
    }
}
