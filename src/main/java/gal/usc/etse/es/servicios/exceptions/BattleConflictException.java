package gal.usc.etse.es.servicios.exceptions;

// 409: la acción puede ser legal, pero no en el estado actual del combate
// (turno desfasado, acción ya enviada, no se espera acción tuya, combate terminado...).
public class BattleConflictException extends RuntimeException {
    public BattleConflictException(String message) {
        super(message);
    }
}
