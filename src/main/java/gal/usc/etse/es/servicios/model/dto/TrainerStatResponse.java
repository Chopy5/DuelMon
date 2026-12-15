package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.TrainerStat;
import gal.usc.etse.es.servicios.model.enums.BattleMode;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Estadísticas de combate de un entrenador en un modo concreto")
public record TrainerStatResponse (
    @Schema(description = "Modo de combate", example = "user-teams")
    BattleMode mode,
    @Schema(description = "Número de victorias", example = "12")
    int wins,
    @Schema(description = "Número de derrotas", example = "5")
    int losses,
    @Schema(description = "Puntuación ELO en ese modo", example = "1240")
    int elo
) {

    public static TrainerStatResponse from(TrainerStat stat) {
        return new TrainerStatResponse(stat.getMode(),stat.getWins(), stat.getLosses(), stat.getElo());
    }
}
