package io.github.muszkarol.recanta.agents.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class WebhookPolicySecurityTest {

    private final WebhookPolicy policy = new WebhookPolicy(
            List.of(".agents.example.com", "Hooks.Partner.Example"), List.of("localhost"));

    @ParameterizedTest
    @ValueSource(strings = {
            "https://bot.agents.example.com/recanta",
            "https://deep.bot.agents.example.com/recanta",
            "https://BOT.AGENTS.EXAMPLE.COM/recanta",
            "HTTPS://bot.agents.example.com/recanta",
            "https://bot.agents.example.com:8443/recanta",
            "https://bot.agents.example.com/a/b?c=d",
            "  https://bot.agents.example.com/padded  ",
            "https://hooks.partner.example/r",
            "https://HOOKS.partner.example/r",
            "http://localhost/hook",
            "http://localhost:9000/hook",
            "http://LOCALHOST:9000/hook"})
    void acceptsOnlyAllowedTargets(String url) {
        assertThat(policy.check(url)).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // plain http outside the development hosts
            "http://bot.agents.example.com/hook",
            "http://hooks.partner.example/hook",
            "http://127.0.0.1/hook",
            "http://localhost.evil.example/hook",
            // suffix and prefix confusion
            "https://agents.example.com/hook",
            "https://xagents.example.com/hook",
            "https://bot.agents.example.com.evil.example/hook",
            "https://bot.agents-example.com/hook",
            "https://agents.example.com.evil/hook",
            "https://sub.hooks.partner.example/hook",
            "https://hooks.partner.example.evil/hook",
            "https://evilhooks.partner.example/hook",
            "https://bot.agents.example.com./hook",
            // credentials and fragments that hide the real target
            "https://user@bot.agents.example.com/hook",
            "https://user:pw@bot.agents.example.com/hook",
            "https://bot.agents.example.com@evil.example/hook",
            "https://bot.agents.example.com:443@evil.example/hook",
            "http://localhost@evil.example/hook",
            "https://bot.agents.example.com/hook#frag",
            "https://bot.agents.example.com/hook#",
            // addresses that point inside the network
            "https://127.0.0.1/hook",
            "https://2130706433/hook",
            "https://0x7f000001/hook",
            "https://[::1]/hook",
            "https://[::ffff:127.0.0.1]/hook",
            "https://169.254.169.254/latest/meta-data",
            "https://10.0.0.1/hook",
            "https://metadata.google.internal/hook",
            "https://localhost/hook",
            // other schemes and shapes
            "ftp://bot.agents.example.com/hook",
            "ws://bot.agents.example.com/hook",
            "wss://bot.agents.example.com/hook",
            "file:///etc/passwd",
            "file://bot.agents.example.com/etc/passwd",
            "javascript:alert(1)",
            "data:text/plain,hello",
            "gopher://bot.agents.example.com/",
            "https:bot.agents.example.com/hook",
            "https:/bot.agents.example.com/hook",
            "//bot.agents.example.com/hook",
            "bot.agents.example.com/hook",
            "/relative/hook",
            "https://",
            "https:///hook",
            // characters that parsers disagree on
            "https://evil.example\\@bot.agents.example.com/",
            "https://evil.example\\.bot.agents.example.com/",
            "https://bot.agents.example.com%00.evil.example/",
            "https://bot.agents.example.com%2f@evil.example/",
            "https://bot.agents.exаmple.com/hook",
            "https://bot_x.agents.example.com/hook",
            "https://bot agents.example.com/hook",
            "https://bot.agents.example.com\n.evil.example/",
            "not a url"})
    void rejectsEverythingElse(String url) {
        assertThatThrownBy(() -> policy.check(url))
                .isInstanceOfSatisfying(AgentException.class,
                        e -> assertThat(e.code()).isEqualTo(AgentException.Code.INVALID));
    }

    @Test
    void treatsAMissingUrlAsNoWebhook() {
        assertThat(policy.check(null)).isNull();
        assertThat(policy.check("")).isNull();
        assertThat(policy.check(" \t ")).isNull();
    }

    @Test
    void allowsNothingWithAnEmptyAllowList() {
        WebhookPolicy closed = new WebhookPolicy(List.of(), List.of());

        assertThatThrownBy(() -> closed.check("https://bot.agents.example.com/"))
                .isInstanceOf(AgentException.class);
        assertThatThrownBy(() -> closed.check("http://localhost/"))
                .isInstanceOf(AgentException.class);
    }

    @Test
    void doesNotLetAnInsecureHostSkipTheSchemeForOthers() {
        WebhookPolicy dev = new WebhookPolicy(List.of(), List.of("localhost"));

        assertThatThrownBy(() -> dev.check("https://localhost/hook")).isInstanceOf(AgentException.class);
        assertThatThrownBy(() -> dev.check("ftp://localhost/hook")).isInstanceOf(AgentException.class);
    }
}
