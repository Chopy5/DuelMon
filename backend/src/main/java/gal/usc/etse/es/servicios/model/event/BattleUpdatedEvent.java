package gal.usc.etse.es.servicios.model.event;

import java.util.UUID;

// Evento de Spring que BattleService publica cuando un combate tiene eventos nuevos.
// Con polling NADIE lo escucha (el cliente consulta cuando quiere).
// Para migrar a SSE basta un @EventListener(BattleUpdatedEvent) que, para cada SseEmitter suscrito
// a ese combate, llame a battleService.poll(...) y empuje las entradas. El núcleo no cambia.
public record BattleUpdatedEvent(UUID battleId, int lastSeq) {}
