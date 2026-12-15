package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exception.BattleConflictException;
import gal.usc.etse.es.servicios.exception.BattleInviteNotFoundException;
import gal.usc.etse.es.servicios.model.dto.BattleInviteAcceptRequest;
import gal.usc.etse.es.servicios.model.dto.BattleInviteRequest;
import gal.usc.etse.es.servicios.model.dto.BattleInviteResponse;
import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import gal.usc.etse.es.servicios.model.entity.Trainer;
import gal.usc.etse.es.servicios.model.enums.BattleMode;
import gal.usc.etse.es.servicios.model.enums.InboxDirection;
import gal.usc.etse.es.servicios.model.enums.InviteStatus;
import gal.usc.etse.es.servicios.repository.TrainerRepository;
import gal.usc.etse.es.servicios.repository.memory.BattleInviteRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Tests unitarios (sin Spring ni BD) del paso del tiempo en las invitaciones de combate: caducidad, límite de
// 10 pendientes y limpieza. Usa el constructor con reloj que MatchingService deja visible para tests.
// Es un test del paquete "service" a propósito: ese constructor es de paquete.
class MatchingServiceExpiryTest {

    private static final Duration TTL = Duration.ofMinutes(5);

    private MutableClock clock;
    private BattleInviteRegistry registry;
    private TrainerRepository trainerRepository;
    private TeamBuilderService teamBuilderService;
    private BattleService battleService;
    private MatchingService service;

    private UUID aliceId;
    private UUID bobId;
    private UUID teamId;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2030-01-01T10:00:00Z"));
        registry = new BattleInviteRegistry();
        trainerRepository = mock(TrainerRepository.class);
        teamBuilderService = mock(TeamBuilderService.class);
        battleService = mock(BattleService.class);
        service = new MatchingService(registry, trainerRepository, teamBuilderService, battleService, TTL, clock);

        aliceId = UUID.randomUUID();
        bobId = UUID.randomUUID();
        teamId = UUID.randomUUID();
        Trainer alice = trainer(aliceId, "alice");
        Trainer bob = trainer(bobId, "bob");
        when(trainerRepository.findByIdAndDeletedAtIsNull(aliceId)).thenReturn(Optional.of(alice));
        when(trainerRepository.findByIdAndDeletedAtIsNull(bobId)).thenReturn(Optional.of(bob));
    }

    // ---------------------------------------------------------------------

    @Test
    void invite_isPendingUntilTheTtl_thenExpired() {
        BattleInviteResponse sent = service.send(aliceId, new BattleInviteRequest(bobId, teamId));
        assertThat(sent.status()).isEqualTo(InviteStatus.PENDING);
        assertThat(sent.expiresAt()).isEqualTo(clock.instant().plus(TTL));

        clock.advance(Duration.ofMinutes(4).plusSeconds(59));
        assertThat(service.get(aliceId, sent.id()).status()).isEqualTo(InviteStatus.PENDING);

        clock.advance(Duration.ofSeconds(2));       // ya pasaron 5 minutos y 1 segundo
        assertThat(service.get(aliceId, sent.id()).status()).isEqualTo(InviteStatus.EXPIRED);
        assertThat(service.get(bobId, sent.id()).status()).isEqualTo(InviteStatus.EXPIRED);
    }

    @Test
    void expiredInvite_disappearsFromBothInboxes() {
        BattleInviteResponse sent = service.send(aliceId, new BattleInviteRequest(bobId, teamId));
        assertThat(service.list(bobId, InboxDirection.IN)).hasSize(1);
        assertThat(service.list(aliceId, InboxDirection.OUT)).hasSize(1);

        clock.advance(TTL.plusSeconds(1));

        assertThat(service.list(bobId, InboxDirection.IN)).isEmpty();
        assertThat(service.list(aliceId, InboxDirection.OUT)).isEmpty();
        // Pero el retador aún puede consultarla por id y ver que caducó
        assertThat(service.get(aliceId, sent.id()).status()).isEqualTo(InviteStatus.EXPIRED);
    }

    @Test
    void expiredInvite_cannotBeAcceptedDeclinedOrCancelled() {
        BattleInviteResponse sent = service.send(aliceId, new BattleInviteRequest(bobId, teamId));
        clock.advance(TTL.plusSeconds(1));

        assertThatThrownBy(() -> service.accept(bobId, sent.id(), new BattleInviteAcceptRequest(UUID.randomUUID())))
                .isInstanceOf(BattleConflictException.class)
                .hasMessageContaining("caducado");
        assertThatThrownBy(() -> service.decline(bobId, sent.id()))
                .isInstanceOf(BattleConflictException.class).hasMessageContaining("caducado");
        assertThatThrownBy(() -> service.cancel(aliceId, sent.id()))
                .isInstanceOf(BattleConflictException.class).hasMessageContaining("caducado");
        // Y no se creó ningún combate
        verify(battleService, never()).createBattle(any(BattleMode.class), any(UUID.class),
                any(PokemonTeam.class), any(UUID.class), any(PokemonTeam.class));
    }

    @Test
    void afterExpiry_theSenderCanInviteTheSameTrainerAgain() {
        service.send(aliceId, new BattleInviteRequest(bobId, teamId));
        // Antes de caducar es un duplicado
        assertThatThrownBy(() -> service.send(aliceId, new BattleInviteRequest(bobId, teamId)))
                .isInstanceOf(gal.usc.etse.es.servicios.exception.DuplicateResourceException.class);

        clock.advance(TTL.plusSeconds(1));

        BattleInviteResponse again = service.send(aliceId, new BattleInviteRequest(bobId, teamId));
        assertThat(again.status()).isEqualTo(InviteStatus.PENDING);
    }

    @Test
    void expiredInvites_doNotCountTowardsTheLimitOfTenPending() {
        // 11 rivales distintos que existen (se crean antes: no se puede crear un mock dentro de otro stub)
        UUID[] rivals = new UUID[11];
        for (int i = 0; i < rivals.length; i++) {
            rivals[i] = UUID.randomUUID();
            Trainer rival = trainer(rivals[i], "rival" + i);
            when(trainerRepository.findByIdAndDeletedAtIsNull(rivals[i])).thenReturn(Optional.of(rival));
        }

        for (int i = 0; i < 10; i++) {
            service.send(aliceId, new BattleInviteRequest(rivals[i], teamId));
        }
        UUID rival10 = rivals[10];
        assertThatThrownBy(() -> service.send(aliceId, new BattleInviteRequest(rival10, teamId)))
                .isInstanceOf(BattleConflictException.class)
                .hasMessageContaining("10");

        clock.advance(TTL.plusSeconds(1));

        // Las 10 caducaron: ya se pueden mandar más
        assertThat(service.send(aliceId, new BattleInviteRequest(rival10, teamId)).status())
                .isEqualTo(InviteStatus.PENDING);
    }

    @Test
    void invites_areKeptForOneHourAfterTheirExpiry_thenPurged() {
        BattleInviteResponse sent = service.send(aliceId, new BattleInviteRequest(bobId, teamId));
        service.decline(bobId, sent.id());      // caduca a los 5 min (t0 + 5 min) aunque ya esté rechazada

        // A los 59 min (menos de 1 h pasada su caducidad) todavía se puede consultar el resultado
        clock.advance(Duration.ofMinutes(59));
        service.purgeInvites();
        assertThat(service.get(aliceId, sent.id()).status()).isEqualTo(InviteStatus.DECLINED);

        // A los 66 min ya pasó más de 1 h desde su caducidad (5 min + 60 min): se limpia
        clock.advance(Duration.ofMinutes(7));
        service.purgeInvites();
        assertThatThrownBy(() -> service.get(aliceId, sent.id()))
                .isInstanceOf(BattleInviteNotFoundException.class);
    }

    @Test
    void purge_neverRemovesAPendingInvite() {
        BattleInviteResponse sent = service.send(aliceId, new BattleInviteRequest(bobId, teamId));

        service.purgeInvites();

        assertThat(service.get(aliceId, sent.id()).status()).isEqualTo(InviteStatus.PENDING);
    }

    @Test
    void cancelAllOf_cancelsPendingInvitesInBothDirections() {
        BattleInviteResponse sent = service.send(aliceId, new BattleInviteRequest(bobId, teamId));

        service.cancelAllOf(bobId);     // bob se da de baja

        assertThat(service.get(aliceId, sent.id()).status()).isEqualTo(InviteStatus.CANCELLED);
        assertThat(service.list(bobId, InboxDirection.IN)).isEmpty();
    }

    // ---------------------------------------------------------------------

    private static Trainer trainer(UUID id, String username) {
        Trainer t = mock(Trainer.class);
        when(t.getId()).thenReturn(id);
        when(t.getUsername()).thenReturn(username);
        when(t.getMail()).thenReturn(username.toLowerCase(Locale.ROOT) + "@test.local");
        return t;
    }

    // Reloj que se puede adelantar a mano
    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
