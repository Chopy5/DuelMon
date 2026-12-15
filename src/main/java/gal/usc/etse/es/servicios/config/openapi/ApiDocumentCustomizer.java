package gal.usc.etse.es.servicios.config.openapi;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import gal.usc.etse.es.servicios.config.HttpCacheConfig;
import gal.usc.etse.es.servicios.model.battle.BattleEvent;
import gal.usc.etse.es.servicios.model.entity.MoveEffect;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.DateTimeSchema;
import io.swagger.v3.oas.models.media.Discriminator;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MapSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;

import java.lang.reflect.RecordComponent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/*
    * Retoques sobre el documento OpenAPI ya generado (se ejecuta una vez, al construir /v3/api-docs)
    *   1. Rutas: springdoc escribe la versión completa (/api/v1.0/...) pero la API se usa como /api/v1/...
    *   2. Errores: todas las respuestas 4xx/5xx en application/problem+json con el esquema Problem
    *      (el ProblemDetail de Spring no sirve: no tiene timestamp, invalidFields... y mete un campo "properties")
    *   3. Caché: ETag, If-None-Match y 304 en las rutas que filtra HttpCacheConfig
    *   4. Polimorfismo: BattleEvent y MoveEffect como oneOf con discriminador "type" y el nombre que escribe Jackson
    *   5. Obligatorios: en las respuestas, todo campo no @Nullable sale como required (útil para generar
    *      tipos del cliente sin que todo sea opcional)
 */
@Component
public class ApiDocumentCustomizer implements OpenApiCustomizer {

    static final String PROBLEM = "Problem";
    private static final String PROBLEM_JSON = "application/problem+json";
    private static final String SCHEMAS_REF = "#/components/schemas/";

    // /api/v1.0/... -> /api/v1/...
    private static final Pattern FULL_VERSION = Pattern.compile("^/api/v(\\d+)\\.0(?=/|$)");

    // Interfaces polimórficas (con @JsonTypeInfo + @JsonSubTypes)
    private static final List<Class<?>> POLYMORPHIC = List.of(BattleEvent.class, MoveEffect.class);

    @Override
    public void customise(OpenAPI openApi) {
        if (openApi.getPaths() == null) {
            return;
        }
        if (openApi.getComponents() == null) {
            openApi.setComponents(new Components());
        }
        if (openApi.getComponents().getSchemas() == null) {
            openApi.getComponents().setSchemas(new LinkedHashMap<>());
        }
        Map<String, Schema> schemas = openApi.getComponents().getSchemas();

        shortenVersionInPaths(openApi);

        schemas.put(PROBLEM, problemSchema());
        openApi.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
            errorsAsProblem(operation);
            if (method == PathItem.HttpMethod.GET && HttpCacheConfig.isPublicPath(path)) {
                documentEtag(operation);
            }
        }));
        schemas.remove("ProblemDetail");   // ya no lo usa nadie

        POLYMORPHIC.forEach(base -> fixPolymorphism(base, schemas));
        markResponseFieldsAsRequired(openApi, schemas);
    }

    // ---------------------------------------------------------------------
    //  1. Rutas
    // ---------------------------------------------------------------------

    private static void shortenVersionInPaths(OpenAPI openApi) {
        Paths shortened = new Paths();
        // Ordenamos por ruta para que el JSON sea estable entre arranques
        new TreeMap<>(openApi.getPaths()).forEach((path, item) ->
                shortened.addPathItem(FULL_VERSION.matcher(path).replaceFirst("/api/v$1"), item));
        openApi.setPaths(shortened);
    }

    // ---------------------------------------------------------------------
    //  2. Errores
    // ---------------------------------------------------------------------

    private static Schema<?> problemSchema() {
        MapSchema invalidByName = new MapSchema();
        invalidByName.additionalProperties(new ArraySchema().items(new StringSchema()));

        Schema<?> problem = new ObjectSchema()
                .description("Error en formato RFC 9457 (Problem Details), con media type `application/problem+json`.")
                .addProperty("type", new StringSchema().format("uri")
                        .description("""
                                Identificador del error: `urn:duelmon:error:<slug>`. Slugs: `bad-request`, \
                                `malformed-body`, `type-mismatch`, `wrong-password`, `http-error` (400); \
                                `unauthenticated`, `invalid-credentials` (401); `not-found` (404); \
                                `battle-conflict`, `duplicate-resource`, `concurrent-update` (409); \
                                `request-body-validation-error`, `query-validation-error`, `invalid-pokemon-team` (422); \
                                `rate-limit` (429); `internal-server-error` (500); `too-busy` (503).""")
                        .example("urn:duelmon:error:not-found"))
                .addProperty("title", new StringSchema().description("Resumen corto del tipo de error").example("Recurso no encontrado"))
                .addProperty("status", new IntegerSchema().description("Código HTTP").example(404))
                .addProperty("detail", new StringSchema().description("Explicación concreta, en español").example("No existe el equipo indicado"))
                .addProperty("instance", new StringSchema().format("uri").description("Ruta de la petición que falló"))
                .addProperty("timestamp", new DateTimeSchema().description("Momento del error (ISO-8601, UTC)"))
                .addProperty("invalidFields", invalidByName.description(
                        "Solo en `request-body-validation-error`: mensajes de validación por campo del cuerpo"))
                .addProperty("invalidParams", new MapSchema()
                        .additionalProperties(new ArraySchema().items(new StringSchema()))
                        .description("Solo en `query-validation-error`: mensajes de validación por parámetro de ruta o consulta"))
                .addProperty("errors", new ArraySchema().items(new StringSchema())
                        .description("Solo en `invalid-pokemon-team`: reglas del equipo incumplidas (en inglés)"));
        problem.setRequired(List.of("type", "title", "status", "timestamp"));
        return problem;
    }

    private static void errorsAsProblem(Operation operation) {
        if (operation.getResponses() == null) {
            return;
        }
        operation.getResponses().forEach((code, response) -> {
            if (code.startsWith("4") || code.startsWith("5")) {
                response.setContent(new Content().addMediaType(PROBLEM_JSON,
                        new MediaType().schema(new Schema<>().$ref(SCHEMAS_REF + PROBLEM))));
            }
        });
    }

    // ---------------------------------------------------------------------
    //  3. Caché con ETag
    // ---------------------------------------------------------------------

    private static void documentEtag(Operation operation) {
        operation.addParametersItem(new HeaderParameter()
                .name("If-None-Match")
                .required(false)
                .description("ETag de la copia que ya tiene el cliente; si no ha cambiado se responde 304 sin cuerpo")
                .schema(new StringSchema()));

        ApiResponse ok = operation.getResponses().get("200");
        if (ok != null) {
            ok.addHeaderObject("ETag", new Header()
                    .description("Huella del contenido, para revalidar con `If-None-Match`")
                    .schema(new StringSchema()));
            ok.addHeaderObject("Cache-Control", new Header()
                    .description("`no-cache, public`: se puede guardar, pero hay que revalidar antes de usarlo")
                    .schema(new StringSchema()));
        }
        operation.getResponses().addApiResponse("304", new ApiResponse()
                .description("No ha cambiado desde el `ETag` indicado en `If-None-Match` (sin cuerpo)"));
    }

    // ---------------------------------------------------------------------
    //  4. Polimorfismo
    // ---------------------------------------------------------------------

    // Deja la interfaz como oneOf + discriminador con el mapeo nombre -> esquema,
    // y cada subtipo como objeto plano con su propiedad "type" fija (sin allOf hacia la interfaz)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void fixPolymorphism(Class<?> base, Map<String, Schema> schemas) {
        Schema baseSchema = schemas.get(base.getSimpleName());
        Map<String, Class<?>> subTypes = typeNames(base);
        if (subTypes.isEmpty() || baseSchema == null) {
            return;
        }

        Map<String, String> mapping = new LinkedHashMap<>();
        List<Schema> oneOf = new ArrayList<>();
        for (Map.Entry<String, Class<?>> subType : subTypes.entrySet()) {
            String typeName = subType.getKey();
            String schemaName = schemaNameOf(subType.getValue());
            Schema subSchema = schemas.get(schemaName);
            if (subSchema == null) {
                continue;
            }
            String ref = SCHEMAS_REF + schemaName;
            mapping.put(typeName, ref);
            oneOf.add(new Schema<>().$ref(ref));

            Schema flat = flatten(subSchema, base.getSimpleName());
            Map<String, Schema> properties = new LinkedHashMap<>();
            properties.put("type", new StringSchema()._enum(List.of(typeName)).example(typeName));
            if (flat.getProperties() != null) {
                properties.putAll(flat.getProperties());
            }
            flat.setProperties(properties);
            Set<String> required = new LinkedHashSet<>();
            required.add("type");
            if (flat.getRequired() != null) {
                required.addAll(flat.getRequired());
            }
            markNullableComponents(subType.getValue(), flat, required);
            flat.setRequired(new ArrayList<>(required));
            schemas.put(schemaName, flat);
        }

        baseSchema.setOneOf(oneOf);
        baseSchema.setDiscriminator(new Discriminator().propertyName("type").mapping(mapping));
        // La interfaz no tiene campos propios: todo está en cada subtipo
        baseSchema.setProperties(null);
        baseSchema.setRequired(null);
        baseSchema.setType(null);
    }

    // Valor de "type" en el JSON -> clase, tal y como lo escribe Jackson:
    //   - con @JsonSubTypes (MoveEffect): el nombre que se le da a cada subtipo ("stat-change")
    //   - con JsonTypeInfo.Id.SIMPLE_NAME y sin @JsonSubTypes (BattleEvent): el nombre simple del record
    //     ("MoveUsed"), y los subtipos son los permitidos por la interfaz sellada
    private static Map<String, Class<?>> typeNames(Class<?> base) {
        Map<String, Class<?>> names = new LinkedHashMap<>();
        JsonSubTypes subTypes = base.getAnnotation(JsonSubTypes.class);
        if (subTypes != null) {
            for (JsonSubTypes.Type subType : subTypes.value()) {
                names.put(subType.name().isBlank() ? subType.value().getSimpleName() : subType.name(), subType.value());
            }
            return names;
        }
        JsonTypeInfo typeInfo = base.getAnnotation(JsonTypeInfo.class);
        if (typeInfo != null && typeInfo.use() == JsonTypeInfo.Id.SIMPLE_NAME && base.isSealed()) {
            for (Class<?> permitted : base.getPermittedSubclasses()) {
                names.put(permitted.getSimpleName(), permitted);
            }
        }
        return names;
    }

    // Dentro de los subtipos springdoc no ve los @Nullable de jspecify: los leemos de los componentes del record
    // y los marcamos como nulos (y no obligatorios)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void markNullableComponents(Class<?> type, Schema schema, Set<String> required) {
        if (!type.isRecord() || schema.getProperties() == null) {
            return;
        }
        for (RecordComponent component : type.getRecordComponents()) {
            Schema property = (Schema) schema.getProperties().get(component.getName());
            if (property != null && component.getAnnotatedType().isAnnotationPresent(Nullable.class)) {
                Set<String> types = new LinkedHashSet<>();
                if (property.getTypes() != null) {
                    types.addAll(property.getTypes());
                } else if (property.getType() != null) {
                    types.add(property.getType());
                }
                types.add("null");
                property.setTypes(types);
                required.remove(component.getName());
            }
        }
    }

    // Quita el allOf [interfaz, campos] que genera springdoc y deja solo los campos
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Schema flatten(Schema schema, String baseName) {
        if (schema.getAllOf() == null) {
            return schema;
        }
        Schema flat = new ObjectSchema();
        flat.setDescription(schema.getDescription());
        for (Object part : schema.getAllOf()) {
            Schema s = (Schema) part;
            if (s.get$ref() != null && s.get$ref().endsWith("/" + baseName)) {
                continue;
            }
            if (s.getProperties() != null) {
                s.getProperties().forEach((k, v) -> flat.addProperty((String) k, (Schema) v));
            }
            if (s.getRequired() != null) {
                s.getRequired().forEach(r -> flat.addRequiredItem((String) r));
            }
        }
        return flat;
    }

    private static String schemaNameOf(Class<?> type) {
        io.swagger.v3.oas.annotations.media.Schema annotation =
                type.getAnnotation(io.swagger.v3.oas.annotations.media.Schema.class);
        return annotation != null && !annotation.name().isBlank() ? annotation.name() : type.getSimpleName();
    }

    // ---------------------------------------------------------------------
    //  5. Campos obligatorios en las respuestas
    // ---------------------------------------------------------------------

    // Solo en los esquemas que se usan en respuestas y no en peticiones: en las peticiones lo obligatorio
    // lo dicen las validaciones (@NotNull, @NotBlank...) y springdoc ya lo pone
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void markResponseFieldsAsRequired(OpenAPI openApi, Map<String, Schema> schemas) {
        List<Schema> inResponses = new ArrayList<>();
        List<Schema> inRequests = new ArrayList<>();
        openApi.getPaths().values().forEach(item -> item.readOperations().forEach(operation -> {
            if (operation.getRequestBody() != null && operation.getRequestBody().getContent() != null) {
                operation.getRequestBody().getContent().values().forEach(m -> inRequests.add(m.getSchema()));
            }
            if (operation.getResponses() != null) {
                operation.getResponses().forEach((code, response) -> {
                    if (code.startsWith("2") && response.getContent() != null) {
                        response.getContent().values().forEach(m -> inResponses.add(m.getSchema()));
                    }
                });
            }
        }));

        Set<String> responseNames = reachable(inResponses, schemas);
        responseNames.removeAll(reachable(inRequests, schemas));

        for (String name : responseNames) {
            Schema schema = schemas.get(name);
            if (schema == null || schema.getProperties() == null) {
                continue;
            }
            Set<String> required = new LinkedHashSet<>();
            if (schema.getRequired() != null) {
                required.addAll(schema.getRequired());
            }
            ((Map<String, Schema>) schema.getProperties()).forEach((field, property) -> {
                if (!isNullable(property)) {
                    required.add(field);
                }
            });
            schema.setRequired(new ArrayList<>(required));
        }
    }

    // Nombres de los esquemas a los que se llega desde los indicados (siguiendo los $ref)
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Set<String> reachable(Collection<Schema> roots, Map<String, Schema> schemas) {
        Set<String> names = new HashSet<>();
        Deque<Schema> pending = new ArrayDeque<>();
        roots.forEach(r -> { if (r != null) pending.add(r); });
        while (!pending.isEmpty()) {
            Schema s = pending.pop();
            if (s.get$ref() != null) {
                String name = s.get$ref().substring(s.get$ref().lastIndexOf('/') + 1);
                if (names.add(name) && schemas.get(name) != null) {
                    pending.add(schemas.get(name));
                }
                continue;
            }
            if (s.getProperties() != null) pending.addAll(((Map<String, Schema>) s.getProperties()).values());
            if (s.getItems() != null) pending.add(s.getItems());
            if (s.getAdditionalProperties() instanceof Schema extra) pending.add(extra);
            if (s.getAllOf() != null) pending.addAll(s.getAllOf());
            if (s.getOneOf() != null) pending.addAll(s.getOneOf());
            if (s.getAnyOf() != null) pending.addAll(s.getAnyOf());
        }
        return names;
    }

    // OpenAPI 3.1 marca los nulos con "null" en la lista de tipos; 3.0 con nullable: true
    @SuppressWarnings("rawtypes")
    private static boolean isNullable(Schema property) {
        if (Boolean.TRUE.equals(property.getNullable())) {
            return true;
        }
        if (property.getTypes() != null && property.getTypes().contains("null")) {
            return true;
        }
        // Un $ref con nulos se escribe como oneOf [ref, null] o anyOf [ref, null]
        for (List<?> alternatives : java.util.Arrays.asList(property.getOneOf(), property.getAnyOf())) {
            if (alternatives != null && alternatives.stream().anyMatch(a ->
                    a instanceof Schema alt && alt.getTypes() != null && alt.getTypes().contains("null"))) {
                return true;
            }
        }
        return false;
    }
}
