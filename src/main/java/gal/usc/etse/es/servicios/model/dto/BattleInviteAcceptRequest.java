package gal.usc.etse.es.servicios.model.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

// Cuerpo de POST /battle-invites/{id}/accept
//   { "teamId": "..." }  -> equipo con el que el invitado acepta combatir (tiene que ser suyo)
public record BattleInviteAcceptRequest(@NotNull(message = "El equipo es obligatorio") UUID teamId) {}
