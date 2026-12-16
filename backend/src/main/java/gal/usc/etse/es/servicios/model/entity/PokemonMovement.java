package gal.usc.etse.es.servicios.model.entity;

import jakarta.persistence.*;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "team_pokemon_moves")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PokemonMovement {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "move_id", nullable = false)
  private Move movementData;

  @Column(name = "remaining_pp", nullable = false)
  private int remainingPP;

  public PokemonMovement(Move movementData) {
    // Si esto viene null, es un fallo de programación.
    if (movementData == null) {
      throw new IllegalArgumentException("Move cannot be null");
    }
    this.movementData = movementData;
    this.remainingPP = movementData.getPp();
  }

  void validate(List<String> errors, String pokemonName) {
    int maxPp = movementData.getPp();
    if (remainingPP < 0 || remainingPP > maxPp) {
      errors.add(
          pokemonName
              + "'s move "
              + movementData.getName()
              + " has invalid PP ("
              + remainingPP
              + "/"
              + maxPp
              + ").");
    }
  }

  /*  Validar que non se introduzcan valores negativos nin superiores aos pp máximos?
      Saír da execución ou notificar e poñer un valor "seguro"?
  */
  public void setRemainingPP(int remainingPP) {
    this.remainingPP = remainingPP;
  }

  public void restorePP() {
    this.remainingPP = this.movementData.getPp();
  }
}
