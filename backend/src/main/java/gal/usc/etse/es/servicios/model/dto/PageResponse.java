package gal.usc.etse.es.servicios.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

// Se encarga de transformar un Page de Spring en un PageResponse, pasándole un metodo para mapear la entidad a dto
@Schema(description = "Respuesta paginada genérica")
public record PageResponse<T>(
        @Schema(description = "Elementos de la página actual")
        List<T> content,
        @Schema(description = "Índice de página actual (base 0)", example = "0")
        int page,
        @Schema(description = "Tamaño máximo de la página", example = "20")
        int size,
        @Schema(description = "Número total de elementos", example = "151")
        long totalElements,
        @Schema(description = "Número total de páginas", example = "8")
        int totalPages
) {

    // Entra algo de tipo E (indetermoinado) y sale algo de tipo T (indeterminado)
    // Se construye a partir de un Page de la entrada, y un mapper que transforma de E a T
    public static <E, T> PageResponse<T> of(Page<E> p, Function<E, T> mapper) {
        return new PageResponse<>(p.getContent().stream().map(mapper).toList(), //Aplica funcion mapper a cada elemento del contenido
                p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }
}