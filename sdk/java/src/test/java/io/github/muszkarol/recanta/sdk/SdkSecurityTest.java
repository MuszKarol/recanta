package io.github.muszkarol.recanta.sdk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class SdkSecurityTest {

    static final String SECRET = WebhookVerifierTest.SECRET;
    static final String BODY = WebhookVerifierTest.BODY;
    static final long TS = 1_765_000_000L;

    final WebhookVerifier verifier = new WebhookVerifier(List.of(SECRET), Duration.ofMinutes(5),
            Clock.fixed(Instant.ofEpochSecond(TS + 100), ZoneOffset.UTC));

    static String sign(String secret, String timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static String valid() {
        return sign(SECRET, String.valueOf(TS), BODY);
    }

    void refused(String header, String body) {
        assertThatThrownBy(() -> verifier.verify(header, body)).isInstanceOfSatisfying(RecantaException.class,
                e -> assertThat(e.code()).isEqualTo(WebhookVerifier.INVALID_SIGNATURE));
    }

    @Test
    void aCorrectSignatureVerifies() {
        assertThat(verifier.verify("t=" + TS + ",v1=" + valid(), BODY).deliveryId()).isEqualTo("whd_1");
    }

    static Stream<String> forgedHeaders() {
        String v1 = valid();
        return Stream.of("", ",", "t=", "v1=", "t=,v1=", "v1=" + v1, "t=" + TS, "t=" + TS + ",v1=",
                "t=" + TS + ",v1=" + v1.substring(1), "t=" + TS + ",v1=" + v1 + "00",
                "t=" + TS + ",V1=" + v1, "T=" + TS + ",v1=" + v1, "t=" + TS + ",v2=" + v1,
                "t=" + (TS + 1) + ",v1=" + v1, "t=" + (TS - 1) + ",v1=" + v1,
                "t=-" + TS + ",v1=" + v1, "t=" + TS + ".0,v1=" + v1, "t=0x" + Long.toHexString(TS) + ",v1=" + v1,
                "t=" + "9".repeat(400) + ",v1=" + v1, "t=" + Long.MAX_VALUE + ",v1=" + v1,
                "t=" + Long.MIN_VALUE + ",v1=" + v1, "t=" + TS + ",v1=" + "0".repeat(64),
                "t=" + TS + ",v1=" + sign(SECRET, "", BODY),
                "t=" + TS + ",v1=" + sign(SECRET.toUpperCase(), String.valueOf(TS), BODY),
                "t=" + TS + ";v1=" + v1, "x".repeat(100_000), String.join(",", List.of("v1=00").stream()
                        .flatMap(s -> Stream.generate(() -> s).limit(10_000)).toList()));
    }

    @ParameterizedTest
    @MethodSource("forgedHeaders")
    void refusesForgedOrMalformedHeaders(String header) {
        refused(header, BODY);
    }

    @Test
    void refusesEmptySecretsUpFront() {
        assertThatThrownBy(() -> new WebhookVerifier(List.of(""), Duration.ofMinutes(5), Clock.systemUTC()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new WebhookVerifier(List.of(SECRET, ""), Duration.ofMinutes(5), Clock.systemUTC()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesANullHeader() {
        refused(null, BODY);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "{}", "x"})
    void refusesBodiesTheSignatureWasNotMadeFor(String body) {
        refused("t=" + TS + ",v1=" + valid(), body);
    }

    @Test
    void refusesEveryChangedBody() {
        Random random = new Random(7);
        String header = "t=" + TS + ",v1=" + valid();
        for (int i = 0; i < 500; i++) {
            char[] chars = BODY.toCharArray();
            int at = random.nextInt(chars.length);
            chars[at] = (char) (chars[at] ^ (1 << random.nextInt(7)));
            refused(header, new String(chars));
        }
    }

    @Test
    void randomHeadersOnlyEverAreRefused() {
        Random random = new Random(11);
        String alphabet = "tv1=,0123456789abcdef -+.x\u0661";
        for (int i = 0; i < 2_000; i++) {
            StringBuilder noise = new StringBuilder();
            for (int n = random.nextInt(80); n > 0; n--) {
                noise.append(alphabet.charAt(random.nextInt(alphabet.length())));
            }
            refused(noise.toString(), BODY);
        }
    }

    private final FakeRecanta server = new FakeRecanta();
    private final RecantaClient client = RecantaClient.builder(server.url())
            .tokens(TokenProvider.of("agent-token")).build();

    @AfterEach
    void stop() {
        server.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {"../../admin", "rev_1/../../x", "rev_1?ack=all", "rev_1#x", "rev 1", "rev%2F1", "/",
            "./x", "x/.", "\u0000", "rev\r\nX-Injected: 1"})
    void keepsIdentifiersInsideTheirPathSegment(String id) {
        server.on("POST", "/api/knowledge/revocations/x/ack", 200, "{}");

        try {
            client.acknowledge(id, 1);
        } catch (RecantaException e) {
            // the fake answers 404 for anything but the stub; only the request path matters here
        }

        assertThat(server.calls).hasSize(1);
        String path = server.calls.get(0).path();
        assertThat(path).startsWith("/api/knowledge/revocations/").endsWith("/ack");
        assertThat(path.substring("/api/knowledge/revocations/".length(), path.length() - "/ack".length()))
                .isEqualTo(id);
        assertThat(server.calls.get(0).headers()).doesNotContainKey("X-Injected");
    }

    @ParameterizedTest
    @ValueSource(ints = {301, 302, 303, 307, 308})
    void neverFollowsRedirects(int status) {
        server.on("POST", "/api/knowledge/search", status, "");

        assertThatThrownBy(() -> client.search("x")).isInstanceOf(RecantaException.class);
        assertThat(server.calls).hasSize(1);
    }

    @Test
    void retriesARefusedTokenOnlyOnce() {
        server.on("POST", "/api/knowledge/search", 401, "{\"title\":\"Unauthorized\"}");

        assertThatThrownBy(() -> client.search("x"))
                .isInstanceOfSatisfying(RecantaException.class, e -> assertThat(e.status()).isEqualTo(401));
        assertThat(server.calls).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"<html>", "{", "[]", "null", "\"x\"", "{\"detail\":{\"a\":1}}", "{\"detail\":[1]}",
            "{\"code\":{}}", ""})
    void errorBodiesAlwaysBecomeRecantaExceptions(String body) {
        server.on("POST", "/api/knowledge/search", 500, body);

        assertThatThrownBy(() -> client.search("x")).isInstanceOfSatisfying(RecantaException.class, e -> {
            assertThat(e.status()).isEqualTo(500);
            assertThat(e.getMessage()).isNotNull().doesNotContain("agent-token");
        });
    }
}
