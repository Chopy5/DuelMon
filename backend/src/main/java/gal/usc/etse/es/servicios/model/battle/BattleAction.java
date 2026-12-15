package gal.usc.etse.es.servicios.model.battle;

// Lo que un jugador puede decidir. Es del dominio: no sabe nada de JSON ni de HTTP
// (el controlador traduce su DTO a esto).
public sealed interface BattleAction {

    // moveSlot: posición 0-3 del movimiento dentro del Pokémon activo
    record UseMove(int moveSlot) implements BattleAction {}

    // teamIndex: posición del Pokémon en el equipo (0-5) al que se quiere cambiar
    record Switch(int teamIndex) implements BattleAction {}
}
