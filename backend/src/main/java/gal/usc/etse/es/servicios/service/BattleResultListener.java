package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.model.event.BattleFinishedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BattleResultListener {
    private final FriendService friendService;
    private final TrainerService trainerService;

    public BattleResultListener(FriendService friendService, TrainerService trainerService) {
        this.friendService = friendService;
        this.trainerService = trainerService;
    }

    @EventListener
    @Retryable(includes = {ConcurrencyFailureException.class},
            maxRetries = 3, delay = 50, multiplier = 2.0, maxDelay = 500, jitter = 20)
    @Transactional
    public void onBattleFinished(BattleFinishedEvent event) {
        friendService.registerResult(event);
        trainerService.registerResult(event);
    }
}
