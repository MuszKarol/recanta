package io.github.muszkarol.recanta.agents.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WebhookPolicyTest {

    private final WebhookPolicy policy = new WebhookPolicy(List.of(".agents.example.com", "hooks.partner.example"),
            List.of("localhost"));

    @Test
    void acceptsHttpsOnAllowedHostsAndHttpOnLocalhost() {
        assertThat(policy.check("https://bot.agents.example.com/recanta")).hasHost("bot.agents.example.com");
        assertThat(policy.check("https://hooks.partner.example/r")).isNotNull();
        assertThat(policy.check("http://localhost:9000/hook")).isNotNull();
        assertThat(policy.check(" ")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://bot.agents.example.com/hook", "https://evil.example/hook",
            "https://agents.example.com.evil.example/hook", "https://user:pw@bot.agents.example.com/",
            "ftp://bot.agents.example.com/", "not a url"})
    void rejectsEverythingElse(String url) {
        assertThatThrownBy(() -> policy.check(url)).isInstanceOf(AgentException.class);
    }
}
