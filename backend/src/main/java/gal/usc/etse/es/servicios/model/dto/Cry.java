package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "URLs de audio con el grito del Pokémon")
public record Cry(
    @Schema(
            description = "URL del archivo de audio del grito",
            example = "http://localhost:8080/cries/0025.ogg")
        String base) {

  // Metodo para generar la URL de un sprite
  private static String buildUrl(String baseUrl, int number) {
    return baseUrl + "/" + "%04d".formatted(number) + ".ogg";
  }

  // Constructor de cries dada la url y numero -> en todos DTO que devuelvan cries se usan
  public static Cry from(String baseUrl, int number) {

    return new Cry(buildUrl(baseUrl, number));
  }
}
