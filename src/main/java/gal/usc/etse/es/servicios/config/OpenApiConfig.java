package gal.usc.etse.es.servicios.config;

import gal.usc.etse.es.servicios.utils.FormatUtils;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.models.media.Schema;
import org.springdoc.core.customizers.ParameterCustomizer;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.JavaType;

import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.List;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "DuelMon API",
                version = "1.0",
                description = """
                        API REST de DuelMon para gestión de entrenadores, Pokédex, construcción de equipos, \
                        amistades, invitaciones de combate y combates Pokémon por turnos.
                        
                        Los errores siguen el formato estándar RFC 9457 (`ProblemDetail`) y los enums se \
                        serializan en formato *slug* en minúsculas con guiones (por ejemplo, `waiting-actions` o `user-teams`).""",
                contact = @Contact(
                        name = "Equipo DuelMon - ETSE USC"
                ),
                license = @License(
                        name = "Uso académico"
                )
        ),
        servers = {
                @Server(url = "/", description = "Servidor actual")
        },
        tags = {
                @Tag(name = "Autenticación", description = "Registro, inicio de sesión, refresco de tokens y cierre de sesión"),
                @Tag(name = "Entrenadores", description = "Gestión del perfil propio y consulta pública de entrenadores"),
                @Tag(name = "Avatares", description = "Catálogo de avatares disponibles"),
                @Tag(name = "Pokédex", description = "Consulta de especies Pokémon y movimientos disponibles"),
                @Tag(name = "Equipos", description = "Creación y gestión de equipos Pokémon del entrenador autenticado"),
                @Tag(name = "Amistades", description = "Gestión de amigos y solicitudes de amistad"),
                @Tag(name = "Emparejamiento", description = "Envío y gestión de invitaciones de combate"),
                @Tag(name = "Combates", description = "Consulta de estado, eventos y envío de acciones en combates activos")
        }
)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Token JWT de acceso obtenido en `POST /api/v1/auth/login`. Introduce únicamente el token (sin el prefijo `Bearer `)."
)
public class OpenApiConfig {

    private static final String APP_BASE_PACKAGE = "gal.usc.etse.es.servicios.";

    /**
     * Adapta los valores de enum en los esquemas de propiedades/DTOs al formato slug
     * usado por JacksonConfig (minúsculas y guiones).
     */
    @Bean
    public PropertyCustomizer slugEnumPropertyCustomizer() {
        return (property, type) -> {
            Class<?> raw = unwrapClass(type != null ? type.getType() : null);
            if (isAppEnum(raw)) {
                applySlugEnums(property, raw);
            }
            return property;
        };
    }

    /**
     * Adapta los valores de enum en parámetros de consulta/ruta al formato slug
     * aceptado por WebMvcConfig.
     */
    @Bean
    public ParameterCustomizer slugEnumParameterCustomizer() {
        return (parameterModel, methodParameter) -> {
            if (parameterModel == null || methodParameter == null) {
                return parameterModel;
            }
            Class<?> paramType = methodParameter.getParameterType();
            if (isAppEnum(paramType) && parameterModel.getSchema() != null) {
                applySlugEnums(parameterModel.getSchema(), paramType);
            }
            return parameterModel;
        };
    }

    private static Class<?> unwrapClass(Type type) {
        if (type instanceof Class<?> cls) {
            return cls;
        }
        if (type instanceof JavaType jt) {
            return jt.getRawClass();
        }
        return null;
    }

    private static boolean isAppEnum(Class<?> cls) {
        return cls != null && cls.isEnum() && cls.getPackageName().startsWith(APP_BASE_PACKAGE);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void applySlugEnums(Schema schema, Class<?> enumClass) {
        List<String> slugs = Arrays.stream(enumClass.getEnumConstants())
                .map(c -> FormatUtils.toSlug(((Enum<?>) c).name()))
                .toList();
        schema.setEnum(slugs);
    }
}
