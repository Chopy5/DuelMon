package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.ArrayList;
import java.util.List;

@Schema(description = "URLs de los sprites e icono del Pokémon")
public record Sprite(
    @Schema(
            description = "URLs de los fotogramas frontales animados",
            example =
                "[\"http://localhost:8080/sprites/front/0025_1.png\","
                    + " \"http://localhost:8080/sprites/front/0025_2.png\"]")
        List<String> front,
    @Schema(
            description = "URLs de los fotogramas traseros animados",
            example =
                "[\"http://localhost:8080/sprites/back/0025_1.png\","
                    + " \"http://localhost:8080/sprites/back/0025_2.png\"]")
        List<String> back,
    @Schema(
            description = "URL del icono del Pokémon",
            example = "http://localhost:8080/sprites/icons/0025.png")
        String icon) {

  private static final int NUM_FRAMES = 2;

  // Metodo para generar la URL de un frame de sprite
  private static String buildFrameUrl(String baseUrl, String direction, int number, int frame) {
    return baseUrl + "/" + direction + "/" + "%04d".formatted(number) + "_" + frame + ".png";
  }

  private static String buildIconUrl(String baseUrl, int number) {
    return baseUrl + "/icons/" + "%04d".formatted(number) + ".png";
  }

  private static List<String> buildFrames(String baseUrl, String direction, int number) {

    List<String> frames = new ArrayList<>(); // ArrayList asegura el mismo orden siempre

    // Por cada frame cramos la URL
    for (int i = 1; i <= NUM_FRAMES; i++) {
      frames.add(buildFrameUrl(baseUrl, direction, number, i));
    }

    // Devolvemos copia inmutable
    return List.copyOf(frames);
  }

  // Constructor de sprites dada la url y numero -> en todo DTO que devuelva sprites se usan
  public static Sprite from(String baseUrl, int number) {

    return new Sprite(
        buildFrames(baseUrl, "front", number),
        buildFrames(baseUrl, "back", number),
        buildIconUrl(baseUrl, number));
  }
}
