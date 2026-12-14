package gal.usc.etse.es.servicios.model.entity;

import gal.usc.etse.es.servicios.exceptions.InvalidPokemonTeamException;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "teams")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PokemonTeam {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "team_id")
    @OrderColumn(name = "slot_index")
    private List<PokemonInTeam> pokemonList = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    public PokemonTeam(List<PokemonInTeam> pokemonList) {
        this.name = "Team";
        this.pokemonList = (pokemonList != null) ? new ArrayList<>(pokemonList) : new ArrayList<>();
    }

    public PokemonTeam(UUID ownerId, String name, List<PokemonInTeam> pokemonList) {
        if (ownerId == null) {
            throw new IllegalArgumentException("ownerId cannot be null");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name cannot be blank");
        }
        this.ownerId = ownerId;
        this.name = name.trim();
        this.pokemonList = (pokemonList != null) ? new ArrayList<>(pokemonList) : new ArrayList<>();
    }

    public void update(String name, List<PokemonInTeam> pokemonList) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name cannot be blank");
        }
        this.name = name.trim();
        this.pokemonList.clear();
        if (pokemonList != null) {
            this.pokemonList.addAll(pokemonList);
        }
    }

    // Podería definirse nalgún outro sitio, se desexamos validar noutro lugar centralizado (buscar cheaters?)

    public void validate() throws InvalidPokemonTeamException {
        List<String> errors = new ArrayList<>();

        if (pokemonList.isEmpty()) {
            errors.add("The team must have at least 1 Pokémon.");
        } else if (pokemonList.size() > 6) {
            errors.add("You can't have more than 6 Pokémon in your team.");
        }

        Set<Species> includedSpecies = new HashSet<>();

        for (PokemonInTeam pokemon : pokemonList) {
            if (pokemon == null) {
                errors.add("Team contains an empty Pokémon slot.");
                continue; // Evita NullPointerException y sigue revisando el resto del equipo
            }

            Species species = pokemon.getPokemonData();
            if (!includedSpecies.add(species)) {
                errors.add(species.getName() + " has already been included. (You can't have two Pokémon of the same species.)");
            }

            // Delega al siguiente nivel pasando la misma lista
            pokemon.validate(errors);
        }

        if (!errors.isEmpty()) {
            throw new InvalidPokemonTeamException(errors);
        }
    }
}
