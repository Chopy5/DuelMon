package gal.usc.etse.es.servicios.model.battle;

public enum BattlePhase {
    // Se espera una acción (movimiento o cambio) de cada bando que no esté "bloqueado" (cargando / recargando)
    WAITING_ACTIONS,
    // Algún Pokémon activo se ha debilitado: su dueño debe elegir sustituto (el otro bando no hace nada)
    WAITING_SWITCH,
    FINISHED
}
