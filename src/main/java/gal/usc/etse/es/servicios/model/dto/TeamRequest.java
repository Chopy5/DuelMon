package gal.usc.etse.es.servicios.model.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record TeamRequest(
        @NotBlank(message = "El nombre del equipo no puede estar vacío")
        @Size(max = 100, message = "El nombre del equipo no puede superar los 100 caracteres")
        String name,

        @NotNull(message = "La lista de Pokémon no puede ser nula")
        @Size(max = 6, message = "Un equipo no puede tener más de 6 Pokémon")
        @Valid
        List<TeamPokemonRequest> pokemon
) {
    public record TeamPokemonRequest(
            @NotBlank(message = "El identificador del Pokémon no puede estar vacío")
            @Size(max = 50, message = "El identificador del Pokémon no puede superar los 50 caracteres")
            String speciesId,

            @NotNull(message = "La lista de movimientos no puede ser nula")
            @Size(max = 4, message = "Un Pokémon no puede tener más de 4 movimientos")
            List<@NotBlank(message = "El identificador del movimiento no puede estar vacío")
            @Size(max = 50, message = "El identificador del movimiento no puede superar los 50 caracteres") String> moves
    ) {}
}
