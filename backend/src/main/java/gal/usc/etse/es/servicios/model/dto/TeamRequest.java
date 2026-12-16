package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

@Schema(description = "Datos para crear o reemplazar un equipo Pokémon")
public record TeamRequest(
    @Schema(description = "Nombre del equipo", example = "Equipo Kanto", maxLength = 100)
        @NotBlank(message = "El nombre del equipo no puede estar vacío")
        @Size(max = 100, message = "El nombre del equipo no puede superar los 100 caracteres")
        String name,
    @Schema(description = "Lista de entre 1 y 6 Pokémon que forman el equipo")
        @NotNull(message = "La lista de Pokémon no puede ser nula")
        @Size(max = 6, message = "Un equipo no puede tener más de 6 Pokémon")
        List<@Valid TeamPokemonRequest> pokemon) {
  @Schema(description = "Configuración de un Pokémon dentro del equipo")
  public record TeamPokemonRequest(
      @Schema(
              description = "Identificador de la especie Pokémon",
              example = "pikachu",
              maxLength = 50)
          @NotBlank(message = "El identificador del Pokémon no puede estar vacío")
          @Size(
              max = 50,
              message = "El identificador del Pokémon no puede superar los 50 caracteres")
          String speciesId,
      @Schema(
              description =
                  "Lista de entre 1 y 4 identificadores de movimientos aprendibles por la especie",
              example = "[\"thunderbolt\", \"quick-attack\"]")
          @NotNull(message = "La lista de movimientos no puede ser nula")
          @Size(max = 4, message = "Un Pokémon no puede tener más de 4 movimientos")
          List<
                  @NotBlank(message = "El identificador del movimiento no puede estar vacío")
                  @Size(
                      max = 50,
                      message =
                          "El identificador del movimiento no puede superar los 50 caracteres")
                  String>
              moves) {}
}
