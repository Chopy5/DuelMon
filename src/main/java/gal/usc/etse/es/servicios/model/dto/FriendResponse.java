package gal.usc.etse.es.servicios.model.dto;

import gal.usc.etse.es.servicios.model.entity.Trainer;

import java.time.Instant;

public record FriendResponse(TrainerSummary trainer, Instant since) {
    public static FriendResponse from(Trainer friend, Instant since, String baseAvatarUrl) {
        return new FriendResponse(TrainerSummary.from(friend, baseAvatarUrl), since);
    }
}
