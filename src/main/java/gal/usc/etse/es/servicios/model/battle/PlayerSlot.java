package gal.usc.etse.es.servicios.model.battle;

// Posición de un jugador dentro de UN combate (no es un usuario, es "el jugador 1" o "el jugador 2").
// Todo el núcleo (motor, eventos, vistas) habla de slots; solo el servicio traduce UUID de usuario -> slot.
public enum PlayerSlot {
    P1,
    P2;

    public PlayerSlot opposite() {
        return this == P1 ? P2 : P1;
    }
}
