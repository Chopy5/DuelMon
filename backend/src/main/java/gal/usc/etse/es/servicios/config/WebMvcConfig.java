package gal.usc.etse.es.servicios.config;

import gal.usc.etse.es.servicios.ratelimit.RateLimitingInterceptor;
import gal.usc.etse.es.servicios.util.FormatUtils;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.converter.ConverterFactory;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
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

    public static final String API = "/api/v{version}"; // Path para versionado

    public static final String V1 = "/api/v1";

    private final RateLimitingInterceptor rateLimitingInterceptor;   // el interceptor que registramos abajo

    public WebMvcConfig(RateLimitingInterceptor rateLimitingInterceptor) {   // Spring lo inyecta al crear esta clase
        this.rateLimitingInterceptor = rateLimitingInterceptor;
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


    // Configuramos prefijo base /api/version para todos los controladores
    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.addPathPrefix(API, HandlerTypePredicate.forBasePackage("gal.usc.etse.es.servicios.controller"));
    }

    // Configuramos versionado
    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        configurer
                .usePathSegment(1)
                .addSupportedVersions("1.0");
                // .setVersionRequired(false); como version va en la ruta, tiene que venir SI o SI
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimitingInterceptor)
                .addPathPatterns("/api/**");   // Para todas las rutas de la API
    }

}