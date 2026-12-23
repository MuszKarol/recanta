package io.github.muszkarol.recanta.commons.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

class TopicsTest {

    @Test
    void followsNamingConvention() {
        assertThat(Topics.KNOWLEDGE_RECALLED).isEqualTo("recanta.recall.knowledge_recalled.v1");
        assertThat(Topics.name("trace", "knowledge_usage", 2)).isEqualTo("recanta.trace.knowledge_usage.v2");
    }

    @Test
    void everyConstantFollowsTheConvention() throws IllegalAccessException {
        for (Field field : Topics.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                assertThat((String) field.get(null)).matches("recanta\\.[a-z][a-z0-9_]*\\.[a-z][a-z0-9_]*\\.v[1-9][0-9]*");
            }
        }
    }

    @Test
    void rejectsInvalidSegments() {
        assertThatThrownBy(() -> Topics.name("Trace", "usage")).isInstanceOf(IllegalArgumentException.class);
    }
}
