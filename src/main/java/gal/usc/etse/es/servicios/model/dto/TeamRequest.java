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
        @Valid
        List<TeamPokemonRequest> pokemon
) {
    public record TeamPokemonRequest(
            @NotBlank(message = "El identificador del Pokémon no puede estar vacío")
            String speciesId,

            @NotNull(message = "La lista de movimientos no puede ser nula")
            List<@NotBlank(message = "El identificador del movimiento no puede estar vacío") String> moves
    ) {}
}
