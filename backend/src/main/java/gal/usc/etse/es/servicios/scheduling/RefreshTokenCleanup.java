package gal.usc.etse.es.servicios.scheduling;

import gal.usc.etse.es.servicios.repository.RefreshTokenRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class RefreshTokenCleanup {
    private final RefreshTokenRepository refreshTokenRepository;

    public RefreshTokenCleanup(RefreshTokenRepository refreshTokenRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
    }

    // Todos los días a las 3 de la mañana borra los tokens caducados de la BD
    @Scheduled(cron = "${duelmon.auth.cleanup-cron:0 0 3 * * *}")
    @Transactional
    public void purgeExpired() {
        refreshTokenRepository.deleteExpired(Instant.now());
    }

}
