package gal.usc.etse.es.servicios.sync;

import gal.usc.etse.es.servicios.model.entity.MoveEffect;
import gal.usc.etse.es.servicios.model.entity.PokemonStats;
import gal.usc.etse.es.servicios.model.enums.MoveClass;
import gal.usc.etse.es.servicios.model.enums.PokemonType;
import gal.usc.etse.es.servicios.model.enums.Target;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class DexSeed {
    private DexSeed() {}

    // DTO para leer movimientos
    record MoveEntry(String id, String name, PokemonType type, MoveClass category,
                     @Nullable Integer power, @Nullable Integer accuracy,
                     int pp, int priority, Target target,
                     @Nullable List<MoveEffect> effects) {}

    record MovesFile(String version, int totalMoves, List<MoveEntry> moves) {}

    // DTO para leer pokemon
    record SpeciesEntry(String id, int number, String name, List<PokemonType> types,
                        PokemonStats stats, @Nullable List<String> moves) {}

    record SpeciesFile(String version, int totalPokemon, List<SpeciesEntry> pokemon) {}

    // Ficheros cargados
    record Loaded(SpeciesFile species, MovesFile moves) {}
}
