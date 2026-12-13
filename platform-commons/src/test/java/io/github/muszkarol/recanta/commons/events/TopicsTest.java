package io.github.muszkarol.recanta.commons.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class TopicsTest {

    @Test
    void followsNamingConvention() {
        assertThat(Topics.KNOWLEDGE_RECALLED).isEqualTo("recanta.recall.knowledge_recalled.v1");
        assertThat(Topics.name("trace", "knowledge_usage", 2)).isEqualTo("recanta.trace.knowledge_usage.v2");
    }

    @Test
    void rejectsInvalidSegments() {
        assertThatThrownBy(() -> Topics.name("Trace", "usage")).isInstanceOf(IllegalArgumentException.class);
    }
}
