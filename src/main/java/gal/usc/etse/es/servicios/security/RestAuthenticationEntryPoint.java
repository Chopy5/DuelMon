package gal.usc.etse.es.servicios.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;


// Implementa interfaz de Spring Security con un solo método, commence()
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    // Se encarga de recorrer los manejadores y elegir el que encaje
    private final HandlerExceptionResolver resolver;

    // Constructor con el resolver
    public RestAuthenticationEntryPoint(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    // Spring Security llama a este método cuando decide que hay que devolver 401 -> haremos que llame al resolver
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException ex) {
        // Delega en el GlobalExceptionHandler
        resolver.resolveException(request, response, null, ex);
    }
}
