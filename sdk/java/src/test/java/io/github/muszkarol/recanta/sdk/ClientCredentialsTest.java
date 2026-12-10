package io.github.muszkarol.recanta.sdk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ClientCredentialsTest {

    private final FakeRecanta server = new FakeRecanta();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-01T10:00:00Z"));

    @AfterEach
    void stop() {
        server.close();
    }

    @Test
    void cachesTheTokenUntilShortlyBeforeExpiry() {
        AtomicInteger n = new AtomicInteger();
        server.on("POST", "/realms/recanta/protocol/openid-connect/token", call -> new FakeRecanta.Reply(200,
                "{\"access_token\":\"tok" + n.incrementAndGet() + "\",\"expires_in\":300,\"token_type\":\"Bearer\"}"));
        var tokens = new ClientCredentials(URI.create(server.url() + "/realms/recanta/protocol/openid-connect/token"),
                "support-bot", "s3cret", "knowledge:search", HttpClient.newHttpClient(), clock);

        assertThat(tokens.token()).isEqualTo("tok1");
        clock.advance(Duration.ofSeconds(200));
        assertThat(tokens.token()).isEqualTo("tok1");
        clock.advance(Duration.ofSeconds(80));
        assertThat(tokens.token()).isEqualTo("tok2");
        tokens.invalidate();
        assertThat(tokens.token()).isEqualTo("tok3");
        assertThat(server.calls.get(0).body())
                .isEqualTo("grant_type=client_credentials&client_id=support-bot&client_secret=s3cret"
                        + "&scope=knowledge%3Asearch");
    }

    @Test
    void failsClearlyWhenTheClientIsRejected() {
        server.on("POST", "/token", 401, "{\"error\":\"invalid_client\"}");
        var tokens = new ClientCredentials(URI.create(server.url() + "/token"), "bot", "wrong", null,
                HttpClient.newHttpClient(), clock);

        assertThatThrownBy(tokens::token).isInstanceOfSatisfying(RecantaException.class,
                e -> assertThat(e.status()).isEqualTo(401));
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
