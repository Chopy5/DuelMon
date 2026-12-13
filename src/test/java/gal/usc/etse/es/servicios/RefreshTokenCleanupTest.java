package gal.usc.etse.es.servicios;

import gal.usc.etse.es.servicios.model.entity.Avatar;
import gal.usc.etse.es.servicios.model.entity.RefreshToken;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.repository.AvatarRepository;
import gal.usc.etse.es.servicios.repository.RefreshTokenRepository;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import gal.usc.etse.es.servicios.security.RefreshTokenCleanup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Solo compila cuando exista RefreshTokenCleanup (arreglo 2 del Paso 4)
@SpringBootTest
class RefreshTokenCleanupTest {

    @Autowired
    private RefreshTokenCleanup cleanup;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private TrainerRepository trainerRepository;
    @Autowired
    private AvatarRepository avatarRepository;

    @Test
    void purgeExpired_removesOnlyExpiredTokens() {
        Avatar avatar = avatarRepository.findById(Avatar.DEFAULT_ID).orElseThrow();
        String name = "c_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        Trainer trainer = trainerRepository.save(new Trainer(name, name + "@test.local", "$2a$10$hashDeRelleno", avatar));

        RefreshToken expired = refreshTokenRepository.save(
                new RefreshToken(UUID.randomUUID().toString(), trainer, Instant.now().minusSeconds(60)));
        RefreshToken valid = refreshTokenRepository.save(
                new RefreshToken(UUID.randomUUID().toString(), trainer, Instant.now().plusSeconds(3600)));

        cleanup.purgeExpired();

        assertThat(refreshTokenRepository.findById(expired.getId())).isEmpty();
        assertThat(refreshTokenRepository.findById(valid.getId())).isPresent();

        // Limpieza de lo que creamos
        refreshTokenRepository.deleteById(valid.getId());
    }
}
