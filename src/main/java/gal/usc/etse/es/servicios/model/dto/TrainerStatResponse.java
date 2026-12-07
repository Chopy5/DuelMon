package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.TrainerStat;
import gal.usc.etse.es.servicios.model.enums.BattleMode;

public record TrainerStatResponse (
    BattleMode mode,
    int wins,
    int losses,
    int elo
) {

    public static TrainerStatResponse from(TrainerStat stat) {
        return new TrainerStatResponse(stat.getMode(),stat.getWins(), stat.getLosses(), stat.getElo());
    }
}
