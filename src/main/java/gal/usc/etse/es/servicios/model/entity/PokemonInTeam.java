package gal.usc.etse.es.servicios.model.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "team_pokemon")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PokemonInTeam {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "species_id", nullable = false)
    private PokemonData pokemonData;

    @Embedded
    private PokemonStats finalStats;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "team_pokemon_id")
    @OrderColumn(name = "move_slot")
    private List<PokemonMovement> pokemonMovements = new ArrayList<>();

    // variable "estado_pokemon" para almacenar no combate?

    // ou múltiples variables "efecto_primario", "efectos_secundarios", "cambios_estado"...?

    public PokemonInTeam(PokemonData pokemonData, List<PokemonMovement> pokemonMovements) {
        // Invariante técnica: fallo de programación si es null
        if (pokemonData == null) {
            throw new IllegalArgumentException("PokemonData cannot be null");
        }
        this.pokemonData = pokemonData;
        this.pokemonMovements = (pokemonMovements != null) ? new ArrayList<>(pokemonMovements) : new ArrayList<>();
        this.finalStats = calculateFinalStats();
    }

    void validate(List<String> errors) {
        String name = pokemonData.getName();

        if (pokemonMovements.size() != 4) {
            errors.add(name + " doesn't have four moves. (Every Pokémon must have four moves.)");
        }

        Set<MovementData> uniqueMoves = new HashSet<>();
        Set<MovementData> learnset = pokemonData.getLearnset();

        for (PokemonMovement movement : pokemonMovements) {
            if (movement == null) {
                errors.add(name + " has an empty move slot.");
                continue;
            }

            // Delega al nivel hoja
            movement.validate(errors, name);

            MovementData moveData = movement.getMovementData();
            if (!uniqueMoves.add(moveData)) {
                errors.add(name + " has duplicate move: " + moveData.getName() + ".");
            }
            if (!learnset.contains(moveData)) {
                errors.add(name + " can't learn " + moveData.getName() + ".");
            }
        }
    }

    public PokemonStats calculateFinalStats() {
        PokemonStats base = pokemonData.getStats();
        return new PokemonStats(
                hp(base.hp()),
                stat(base.atk()),
                stat(base.def()),
                stat(base.spa()),
                stat(base.spd()),
                stat(base.spe())
        );
    }

    static int stat(int base) { return (2 * base + 31) * 50 / 100 + 5; }
    static int hp(int base)   { return (2 * base + 31) * 50 / 100 + 50 + 10; }
}
