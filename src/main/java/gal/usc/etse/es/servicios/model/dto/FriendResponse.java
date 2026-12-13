package gal.usc.etse.es.servicios.model.dto;

import java.time.Instant;
import java.util.UUID;

// Un amigo visto desde mi lista: quién es y desde cuándo
public record FriendResponse(UUID id, String username, Instant since) {}
