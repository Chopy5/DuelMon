package gal.usc.etse.es.servicios.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static gal.usc.etse.es.servicios.config.WebMvcConfig.API;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final String jwtSecret;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final List<String> allowedOrigins;

    public SecurityConfig(@Value("${duelmon.jwt.secret}") String jwtSecret,
                          RestAuthenticationEntryPoint authenticationEntryPoint,
                          @Value("${duelmon.cors.allowed-origins}") List<String> allowedOrigins) {

        // Comprobamos que el secret es correcto
        if (jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("El secreto debe tener al menos 32 bytes");
        }

        this.jwtSecret = jwtSecret;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.allowedOrigins = allowedOrigins;
    }

    // Hash BCrypt
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // AuthenthicationManager del propio Spring
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        // Spring lo configura solo, enlazando TrainerUserDetailsService y el PasswordEncoder
        return config.getAuthenticationManager();
    }

    // Cadena de filtros de seguridad por la que pasa cada petición HTTP
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .cors(cors -> cors.configurationSource(corsConfigurationSource())) // CORS antes que la autenticación -> el preflight (OPTIONS) no lleva token
                .csrf(csrf -> csrf.disable())   // Desactiva CSRF -> no nos afecta, no hay cookies de sesión
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS)) // Política stateless

                // Permitimos peticiones a /auth y catálogos, lo demás requiere estar autenticado
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(API + "/auth/**").permitAll()                  // cosas de autenticación
                        .requestMatchers(HttpMethod.GET, API + "/dex/**").permitAll()   // pokedex
                        .requestMatchers(HttpMethod.GET, API + "/avatars", API + "/avatars/*").permitAll() // avatares (lista y uno concreto)
                        .requestMatchers("/static/**").permitAll()     // los sprites, sonidos y avatares
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll() // documentación OpenAPI y Swagger UI
                        .anyRequest().authenticated())

                // Petición sin token va aquí
                .exceptionHandling(ex -> ex.authenticationEntryPoint(authenticationEntryPoint))

                // Activa o filtro nativo de Spring para validar Bearer Tokens
                // Indicamos que son JWT (usa nuestros decoder y encoder)
                // Le indicamos el converter para obtener la autenticación a partir del token
                .oauth2ResourceServer(oauth2 -> oauth2
                        // Token presente pero inválido o caducado
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .build();
    }

    // CORS: solo los orígenes de duelmon.cors.allowed-origins (el front) pueden llamar a la API desde el navegador
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        // Cabeceras que el front puede leer en la respuesta
        config.setExposedHeaders(List.of("Location", "Retry-After", "WWW-Authenticate"));
        config.setAllowCredentials(false);  // Usamos Bearer token, no cookies
        config.setMaxAge(3600L);            // El navegador cachea el preflight 1 hora

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    // Decodificador de JWT -> verificar tokens
    @Bean
    public JwtDecoder jwtDecoder(ActiveTrainerChecker activeTrainerChecker) {

        // Clave secreta para verificar
        SecretKey key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");

        // El decodificador lee el token y lo verifica
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();

        // Función validadora de tokens
        OAuth2TokenValidator<Jwt> activeAccount = jwt -> activeTrainerChecker.isActive(UUID.fromString(jwt.getSubject()))   // Comprueba que el usuario está activo, si está borrado ERROR
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "La cuenta ya no existe", null));

        // Le metemos la función al validador
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(), activeAccount));

        return decoder;
    }

    // Codificador de JWT -> firmar tokens
    @Bean
    public JwtEncoder jwtEncoder() {

        // Usa la clave secreta pero para firmar
        SecretKey key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    // Obtiene la autenticación de una petición, a partir del JWT ya validado -> Spring lo llama después de comprobar la firma y caducidad
    private JwtAuthenticationConverter jwtAuthenticationConverter() {

        // Obtiene la lista de autoridades/permisos
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();

        // Le decimos que lea el claim roles -> es el que ponemos con JwtService al crear el token
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");

        // Crea conversor para extraer la autenticacion del token
        JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();

        // le asignamos el conversor de permisos
        jwtConverter.setJwtGrantedAuthoritiesConverter(authorities);

        // Devuelve el conversor
        return jwtConverter;
    }
}