package gal.usc.etse.es.servicios.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

import java.util.List;

import static gal.usc.etse.es.servicios.config.WebMvcConfig.API;

// Ponemos filtro para etags, que calcula hash del cuerpo de la petición
@Configuration
public class HttpcacheConfig {

    // URLs publicas
    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/*/dex/species",
            "/api/*/dex/species/*",
            "/api/*/dex/species/*/moves",
            "/api/*/dex/moves",
            "/api/*/dex/moves/*",
            "/api/*/avatars"
    );

    // Lo privado no lo cacheamos -> menos riesgo y tampoco ahorrariamos mucho
    // Tampoco cacheamos amistades, solicitudes, ni busquedas de entrenadores -> cambian mucho

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    // Filtramos para que solo aplique Etag en las rutas publicas
    // En las privadas no pasaria nada pero no se usa porque no cachea
    @Bean
    public ShallowEtagHeaderFilter shallowEtagHeaderFilter() {
        return new ShallowEtagHeaderFilter() {

            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {

                String path = request.getRequestURI();

                // Si hace match con al menos una
                boolean esPublica = PUBLIC_PATHS.stream().anyMatch(p -> MATCHER.match(p, path));

                // Solo GET y solo las rutas públicas
                return !request.getMethod().equals("GET") || !esPublica;
            }
        };
    }
}
