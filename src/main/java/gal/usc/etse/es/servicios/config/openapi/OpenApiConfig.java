package gal.usc.etse.es.servicios.config.openapi;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.info.License;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Configuration;

/*
    * Definición general del documento OpenAPI (/v3/api-docs) y de Swagger UI (/swagger-ui.html)
    * Aquí solo va lo que es común a toda la API: datos generales, etiquetas y esquema de seguridad
    * Lo que se repite en cada operación (errores, cabeceras, rate limit...) lo añaden los customizers
    * de este mismo paquete, para no repetirlo a mano en cada controlador:
    *   - SlugEnumModelConverter: enums como slug (igual que JacksonConfig)
    *   - ApiOperationCustomizer: errores comunes según lo que tenga cada método
    *   - ApiDocumentCustomizer: rutas /api/v1, esquema Problem, ETag, polimorfismo y campos obligatorios
    * Seguridad: por defecto TODO exige token (igual que anyRequest().authenticated() en SecurityConfig);
    * los controladores públicos lo anulan con @SecurityRequirements vacío
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "DuelMon API",
                version = "1.0",
                description = """
                        API REST de DuelMon: entrenadores, Pokédex, equipos, amistades, invitaciones de combate \
                        y combates Pokémon por turnos.

                        **Versionado**: todas las rutas cuelgan de `/api/v1`.

                        **Autenticación**: `POST /api/v1/auth/login` devuelve `accessToken` (JWT, 15 min) y \
                        `refreshToken` (opaco, 7 días, se rota en cada `POST /api/v1/auth/refresh`). El access token \
                        se manda en `Authorization: Bearer <token>`. Son públicos `/auth/**`, `GET /dex/**` y \
                        `GET /avatars/**`; todo lo demás exige token. El jugador es siempre el sujeto del token: \
                        nunca se manda el id propio en la ruta ni en el cuerpo (`/me/...` = lo mío, \
                        `/trainers/...` = datos públicos de otros).

                        **Errores** (RFC 9457, `application/problem+json`): `type` = `urn:duelmon:error:<slug>`, \
                        más `title`, `status`, `detail` y `timestamp`. Los recursos ajenos devuelven **404** \
                        (nunca 403) para no revelar que existen. Criterio: 400 = sintaxis o regla simple; \
                        422 = validación de campos/parámetros/equipo; 409 = conflicto de estado o duplicado. Los errores \
                        que genera Spring antes de llegar a un endpoint (ruta inexistente, método no permitido, \
                        parámetro obligatorio ausente) salen con el mismo formato y `type` = `urn:duelmon:error:http-error`.

                        **Enums**: en JSON y en los parámetros se escriben como *slug* en minúsculas con guiones \
                        (`user-teams`, `super-effective`); en los parámetros también se aceptan en mayúsculas.

                        **Paginación**: `page` (base 0) y `size`; la respuesta es `{content, page, size, \
                        totalElements, totalPages}`. El orden lo fija el servidor.

                        **Límite de peticiones**: algunos endpoints están limitados por IP (se indica en cada uno). \
                        Si se supera: 429 con `Retry-After` (segundos).

                        **Caché**: el catálogo público (dex y avatares) lleva `ETag`; el cliente revalida con \
                        `If-None-Match` y recibe 304 si no cambió. Los ficheros de sprites, gritos y avatares se \
                        sirven aparte en `/static/...` (fuera de `/api/v1`, públicos).

                        **CORS**: solo los orígenes configurados en `duelmon.cors.allowed-origins` (por defecto \
                        `http://localhost:5173`, el front) pueden llamar a la API desde un navegador. El front puede \
                        leer las cabeceras `Location`, `Retry-After` y `WWW-Authenticate`.

                        **Combates**: transporte por *polling*. Una acción se acepta con 202 y su resultado llega \
                        por `GET /battles/{battleId}/events?after=<lastSeq>`.""",
                contact = @Contact(name = "Equipo DuelMon - ETSE USC"),
                license = @License(name = "Uso académico")
        ),
        servers = @Server(url = "/", description = "Servidor actual"),
        security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH),
        // El orden de las etiquetas es el orden en que salen en Swagger UI
        tags = {
                @Tag(name = OpenApiConfig.TAG_AUTH, description = "Registro, inicio y cierre de sesión y renovación de tokens"),
                @Tag(name = OpenApiConfig.TAG_PROFILE, description = "Perfil del entrenador autenticado"),
                @Tag(name = OpenApiConfig.TAG_TRAINERS, description = "Datos públicos y búsqueda de otros entrenadores"),
                @Tag(name = OpenApiConfig.TAG_TEAMS, description = "Equipos Pokémon propios"),
                @Tag(name = OpenApiConfig.TAG_FRIENDS, description = "Amigos y solicitudes de amistad"),
                @Tag(name = OpenApiConfig.TAG_INVITES, description = "Retos entre entrenadores (viven en memoria, caducan a los 5 minutos)"),
                @Tag(name = OpenApiConfig.TAG_BATTLES, description = "Estado, eventos y acciones de los combates por turnos (polling)"),
                @Tag(name = OpenApiConfig.TAG_DEX, description = "Catálogo de especies y movimientos (público, con ETag)"),
                @Tag(name = OpenApiConfig.TAG_AVATARS, description = "Catálogo de avatares (público, con ETag)")
        }
)
@SecurityScheme(
        name = OpenApiConfig.BEARER_AUTH,
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Access token obtenido en `POST /api/v1/auth/login` o `/auth/refresh`. Pega solo el token, sin el prefijo `Bearer `."
)
public class OpenApiConfig {

    // Nombre del esquema de seguridad
    public static final String BEARER_AUTH = "bearerAuth";

    // Nombres de las etiquetas -> constantes para no escribirlas distinto en cada controlador
    public static final String TAG_AUTH = "Autenticación";
    public static final String TAG_PROFILE = "Perfil";
    public static final String TAG_TRAINERS = "Entrenadores";
    public static final String TAG_TEAMS = "Equipos";
    public static final String TAG_FRIENDS = "Amistades";
    public static final String TAG_INVITES = "Invitaciones de combate";
    public static final String TAG_BATTLES = "Combates";
    public static final String TAG_DEX = "Pokédex";
    public static final String TAG_AVATARS = "Avatares";
}
