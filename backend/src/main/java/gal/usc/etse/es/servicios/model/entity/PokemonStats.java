package gal.usc.etse.es.servicios.model.entity;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Embeddable;

@Embeddable
@Schema(description = "Estadísticas de un Pokémon (base o finales)")
public record PokemonStats(
    @Schema(description = "Puntos de salud (PS / HP)", example = "35")
    int hp,
    @Schema(description = "Ataque físico", example = "55")
    int atk,
    @Schema(description = "Defensa física", example = "40")
    int def,
    @Schema(description = "Ataque especial", example = "50")
    int spa,
    @Schema(description = "Defensa especial", example = "50")
    int spd,
    @Schema(description = "Velocidad", example = "90")
    int spe
) {
    public int total() {
        return hp + atk + def + spa + spd + spe;
    }
}
