package gal.usc.etse.es.servicios.model.dto;

public record Cry(String base) {

    // Metodo para generar la URL de un sprite
    private static String buildUrl(String baseUrl, int number) {
        return baseUrl + "/" + "%04d".formatted(number) + ".ogg";
    }

    // Constructor de cries dada la url y numero -> en todos DTO que devuelvan cries se usan
    public static Cry from(String baseUrl, int number) {

        return new Cry(buildUrl(baseUrl, number));
    }
}
