package gal.usc.etse.es.servicios.exceptions;

// 400 (hereda el manejador de InvalidInputException): la acción es ilegal por sí misma,
// p. ej. movimiento inexistente, sin PP o cambio a un Pokémon debilitado.
public class InvalidBattleActionException extends InvalidInputException {
    public InvalidBattleActionException(String message) {
        super(message);
    }
}
