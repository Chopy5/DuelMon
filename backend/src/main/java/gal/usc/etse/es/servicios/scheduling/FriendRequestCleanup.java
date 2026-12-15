package gal.usc.etse.es.servicios.scheduling;

import gal.usc.etse.es.servicios.repository.FriendRequestRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class FriendRequestCleanup {

    private final FriendRequestRepository requestRepository;

    public FriendRequestCleanup(FriendRequestRepository requestRepository) {
        this.requestRepository = requestRepository;
    }

    // Todos los días a las 3 de la mañana borra las solicitudes caducadas de la BD
    @Scheduled(cron = "${duelmon.friends.cleanup-cron:0 0 3 * * *}")
    @Transactional
    public void purgeExpired() {
        requestRepository.deleteAllExpired(Instant.now());
    }
}