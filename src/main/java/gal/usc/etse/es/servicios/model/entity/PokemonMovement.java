package gal.usc.etse.es.servicios.model.entity;

import gal.usc.etse.es.servicios.model.dto.MovementResponse;
import lombok.Getter;

import java.util.List;

@Getter
public class PokemonMovement {

    private final MovementData movementData;
    private int remainingPP;

    public PokemonMovement(MovementData movementData) {
        // Invariante técnica: fallo de programación si es null
        if (movementData == null) {
            throw new IllegalArgumentException("MovementData cannot be null");
        }
        this.movementData = movementData;
        this.remainingPP = movementData.getPp();
    }

    void validate(List<String> errors, String pokemonName) {
        int maxPp = movementData.getPp();
        if (remainingPP < 0 || remainingPP > maxPp) {
            errors.add(pokemonName + "'s move " + movementData.getName() + " has invalid PP (" + remainingPP + "/" + maxPp + ").");
        }
    }

    /*  Validar que non se introduzcan valores negativos nin superiores aos pp máximos?
        Saír da execución ou notificar e poñer un valor "seguro"?
    */
    public void setRemainingPP(int remainingPP){this.remainingPP = remainingPP;}
    public void restorePP(){this.remainingPP = this.movementData.getPp();}

}
