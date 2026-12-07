package gal.usc.etse.es.servicios.model.entity;

import gal.usc.etse.es.servicios.model.enums.PokemonType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "species")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)

// Usamos el id para el equals
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Species {
    @Id
    @EqualsAndHashCode.Include
    @Column(length = 50)
    private String id;

    @Column(nullable = false, unique = true)
    private int number;

    @Column(nullable = false,length = 50)
    private String name;

    // EnumType.STRING para almacenar el nombre del enum en la base de datos en vez de su indice
    @Enumerated(EnumType.STRING)
    @Column(name = "primary_type", nullable = false) // No usar - en nombres de tablas en sql, son la resta
    private PokemonType primaryType;

    @Nullable
    @Enumerated(EnumType.STRING)
    @Column(name = "secondary_type")
    private PokemonType secondaryType;

    @Embedded
    private PokemonStats stats;

    // Usamos set para los movimientos
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "species_moves",
            joinColumns = @JoinColumn(name = "species_id"),
            inverseJoinColumns = @JoinColumn(name = "move_id"))
    private Set<Move> learnset = new HashSet<>();

    // Constructor completo para crear la especie la primera vez
    public Species(String id, int number, String name, PokemonType primaryType,
                   @Nullable PokemonType secondaryType, PokemonStats stats,
                   Set<Move> learnset) {
        this.id = id;
        this.updateFrom(number, name, primaryType, secondaryType, stats, learnset);
    }

    // Metodo de sincronizacion para actualizar datos desde el JSON si cambian -> por ahora no nos sirve
    public void updateFrom(int number, String name, PokemonType primaryType,
                           @Nullable PokemonType secondaryType, PokemonStats stats,
                           Set<Move> learnset) {
        this.number = number;
        this.name = name;
        this.primaryType = primaryType;
        this.secondaryType = secondaryType;
        this.stats = stats;

        // reutilizamos lo que nos crea hibernate, si reasignaramos lo sobreescribiriamos
        this.learnset.clear();
        this.learnset.addAll(learnset);
    }
}
