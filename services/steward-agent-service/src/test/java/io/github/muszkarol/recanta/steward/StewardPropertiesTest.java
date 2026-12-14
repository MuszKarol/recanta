package io.github.muszkarol.recanta.steward;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StewardPropertiesTest {

    @Test
    void aBlankModelLetsTheGatewayChoose() {
        assertThat(new StewardProperties.Models("http://g", "models", "").model()).isNull();
        assertThat(new StewardProperties.Models("http://g", "models", " ").model()).isNull();
        assertThat(new StewardProperties.Models("http://g", "models", "local-chat").model()).isEqualTo("local-chat");
    }
}
