package gal.usc.etse.es.servicios.config.openapi;

import gal.usc.etse.es.servicios.utils.FormatUtils;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.media.Schema;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

/*
    * Conversor de modelos de springdoc para que los enums salgan como slug en la documentación
    * JacksonConfig serializa nuestros enums como slug (USER_TEAMS -> user-teams), pero springdoc por defecto
    * lista las constantes de Java. Este conversor pasa por TODOS los esquemas que genera springdoc
    * (propiedades, elementos de listas, respuestas y parámetros) y cambia los valores del enum por su slug
    * Como es un bean ModelConverter, springdoc lo registra solo
 */
@Component
public class SlugEnumModelConverter implements ModelConverter {

    // Solo nuestros enums (igual que JacksonConfig)
    private static final String BASE_PACKAGE = "gal.usc.etse.es.servicios.";

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public Schema resolve(AnnotatedType type, ModelConverterContext context, Iterator<ModelConverter> chain) {
        // Primero dejamos que springdoc genere el esquema normal
        Schema schema = chain.hasNext() ? chain.next().resolve(type, context, chain) : null;

        Class<?> raw = rawClass(type);
        if (schema != null && raw != null && raw.isEnum() && raw.getPackageName().startsWith(BASE_PACKAGE)) {
            schema.setEnum(slugs(raw));
        }
        return schema;
    }

    // Lista de slugs de un enum, en el orden en que se declaran
    static List<String> slugs(Class<?> enumClass) {
        return Arrays.stream(enumClass.getEnumConstants())
                .map(c -> FormatUtils.toSlug(((Enum<?>) c).name()))
                .toList();
    }

    // Clase Java del tipo que se está resolviendo (puede venir como Class o como tipo genérico de Jackson)
    private static Class<?> rawClass(AnnotatedType type) {
        if (type == null || type.getType() == null) {
            return null;
        }
        if (type.getType() instanceof Class<?> cls) {
            return cls;
        }
        return Json.mapper().constructType(type.getType()).getRawClass();
    }
}
