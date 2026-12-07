package gal.usc.etse.es.servicios.config;

import gal.usc.etse.es.servicios.utils.FormatUtils;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.converter.ConverterFactory;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/*
    * Configuración de Spring MVC para la conversión de Strings a Enums
    * Definimos un configuration que se escanea al inicio en Spring
    * Spring configura MVC cogiendo todos los beans de tipo WebMvcConfigurer -> coge este
    * Añadimos una fabrica de conversores para convertir Strings a Enums
    * Spring MVC llama a la fabrica para obtener un conversor concreto para cada tipo de Enum cuando realice la conversion
 */

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    public static final String V1 = "/api/v1"; // Path para v1

    // Le ponemos type = v1
    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.addPathPrefix(V1, HandlerTypePredicate.forBasePackage("gal.usc.etse.es.servicios.controller"));
    }

    // Metodo que llama Spring para registrar los conversores
    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverterFactory(new ConverterFactory<String, Enum>() {
            @Override
            public <T extends Enum> Converter<String, T> getConverter(Class<T> targetType) {
                return source -> {
                    // Si el parámetro viene vacío lo tratamos como nulo (no se filtra por ese campo)
                    if (source == null || source.isBlank()) {
                        return null;
                    }


                    return (T) FormatUtils.toEnum(targetType, source);
                };
            }
        });
    }
}