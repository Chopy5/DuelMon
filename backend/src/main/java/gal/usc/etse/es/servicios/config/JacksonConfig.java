package gal.usc.etse.es.servicios.config;

import gal.usc.etse.es.servicios.util.FormatUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.DeserializationConfig;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.SerializationConfig;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.deser.ValueDeserializerModifier;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.ValueSerializerModifier;

// Los enums de la aplicación se guardan y reciben como slug en JSON.

@Configuration
public class JacksonConfig {

  // Para que solo se aplique sobre los enums de nuestros paquetes
  private static final String BASE_PACKAGE = "gal.usc.etse.es.servicios.";

  // Definimos un módulo con serializadores personalizados -> Spring lo registra en el ObjectMapper
  @Bean
  public SimpleModule slugEnumModule() {
    SimpleModule module = new SimpleModule();

    // Serializa los enums de la aplicación como slug.
    module.setSerializerModifier(
        new ValueSerializerModifier() {
          @Override
          public ValueSerializer<?> modifyEnumSerializer(
              SerializationConfig config,
              JavaType type,
              BeanDescription.Supplier description,
              ValueSerializer<?> defaultSerializer) {
            if (type.getRawClass().getPackageName().startsWith(BASE_PACKAGE)) {
              return new SlugEnumSerializer();
            }

            return defaultSerializer;
          }
        });

    // También acepta slugs al deserializar.
    module.setDeserializerModifier(
        new ValueDeserializerModifier() {
          @Override
          public ValueDeserializer<?> modifyEnumDeserializer(
              DeserializationConfig config,
              JavaType type,
              BeanDescription.Supplier description,
              ValueDeserializer<?> defaultDeserializer) {
            // Obtiene la clase enum que Jackson está deserializando
            Class<?> enumClass = type.getRawClass();

            // Si el enum es de la aplicación aplica nuestro deserializador
            if (enumClass.getPackageName().startsWith(BASE_PACKAGE)) {
              return new SlugEnumDeserializer(enumClass);
            }

            // Si no mantiene el default
            return defaultDeserializer;
          }
        });

    return module;
  }

  // Serializador para convertir el enum a slug
  private static final class SlugEnumSerializer extends ValueSerializer<Enum<?>> {
    @Override
    public void serialize(Enum<?> value, JsonGenerator generator, SerializationContext context)
        throws JacksonException {
      generator.writeString(FormatUtils.toSlug(value.name()));
    }
  }

  // Deserializador para convertir el slug recibido al enum
  private static final class SlugEnumDeserializer extends ValueDeserializer<Object> {
    private final Class<?> enumClass;

    private SlugEnumDeserializer(Class<?> enumClass) {
      this.enumClass = enumClass;
    }

    @Override
    @SuppressWarnings({
      "rawtypes",
      "unchecked"
    }) // Quitamos warnings, sabemos que la clase es enum seguro
    public Object deserialize(JsonParser parser, DeserializationContext context)
        throws JacksonException {
      String value = parser.getString();
      // Si el texto está vacío saca null
      if (value.isBlank()) {
        return null;
      }

      // Normaliza el texto y busca el enum correspondiente.
      return FormatUtils.toEnum((Class) enumClass, value);
    }
  }
}
