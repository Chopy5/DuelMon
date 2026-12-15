package gal.usc.etse.es.servicios.model.battle;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// Test unitario (sin Spring): cada evento permitido por la interfaz sellada tiene que estar en @JsonSubTypes,
// con un nombre único en kebab-case. Si no, Jackson no sabría escribir/leer el "type" de ese evento.
class BattleEventSubTypesTest {

    private static final JsonSubTypes.Type[] SUBTYPES = BattleEvent.class.getAnnotation(JsonSubTypes.class).value();

    @Test
    void everyPermittedRecordIsRegistered() {
        List<Class<?>> registered = Arrays.stream(SUBTYPES).<Class<?>>map(JsonSubTypes.Type::value).toList();
        assertThat(registered).containsExactlyInAnyOrder(BattleEvent.class.getPermittedSubclasses());
    }

    @Test
    void namesAreUniqueAndKebabCase() {
        List<String> names = Arrays.stream(SUBTYPES).map(JsonSubTypes.Type::name).toList();
        assertThat(names).doesNotHaveDuplicates();
        assertThat(names).allMatch(n -> n.matches("[a-z]+(-[a-z]+)*"));
    }
}
