package io.github.muszkarol.recanta.commons.context;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class IdsTest {

    @Test
    void producesPrefixedSortableIds() {
        String earlier = Ids.newId("rcl", Instant.parse("2026-11-23T09:00:00Z"));
        String later = Ids.newId("rcl", Instant.parse("2026-11-23T09:00:01Z"));

        assertThat(earlier).matches("rcl_[0-9A-HJKMNP-TV-Z]{26}");
        assertThat(earlier.compareTo(later)).isNegative();
    }
}
