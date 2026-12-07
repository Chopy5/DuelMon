package gal.usc.etse.es.servicios.model.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

// Se encarga de transformar un Page de Spring en un PageResponse, pasándole un metodo para mapear la entidad a dto
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    // Entra algo de tipo E (indetermoinado) y sale algo de tipo T (indeterminado)
    // Se construye a partir de un Page de la entrada, y un mapper que transforma de E a T
    public static <E, T> PageResponse<T> of(Page<E> p, Function<E, T> mapper) {
        return new PageResponse<>(p.getContent().stream().map(mapper).toList(), //Aplica funcion mapper a cada elemento del contenido
                p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }
}