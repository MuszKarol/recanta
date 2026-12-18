package io.github.muszkarol.recanta.revocations.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class WebhookSignatureSecurityTest {

    private static final Instant AT = Instant.ofEpochSecond(1_765_000_000L);
    private static final byte[] SECRET = bytes("whsec_test");
    private static final String BODY = "{\"type\":\"chunk.revoked\",\"chunkId\":\"chk_1\"}";

    private final String header = WebhookSignature.header(List.of(SECRET), AT, BODY);

    @ParameterizedTest
    @ValueSource(strings = {"{\"type\":\"chunk.revoked\",\"chunkId\":\"chk_2\"}",
            "{\"type\":\"chunk.revoked\",\"chunkId\":\"chk_1\"} ", " {\"type\":\"chunk.revoked\",\"chunkId\":\"chk_1\"}",
            "{\"chunkId\":\"chk_1\",\"type\":\"chunk.revoked\"}", "{\"type\":\"chunk.revoked\",\"chunkId\":\"chk_1\"}\n",
            "", "{}"})
    void anyChangeToTheBodyChangesTheSignature(String body) {
        assertThat(v1(WebhookSignature.header(List.of(SECRET), AT, body))).isNotEqualTo(v1(header));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 1, 60, 3_600, -3_600})
    void anotherTimestampChangesTheSignature(long shift) {
        assertThat(v1(WebhookSignature.header(List.of(SECRET), AT.plusSeconds(shift), BODY))).isNotEqualTo(v1(header));
    }

    @Test
    void theTimestampCannotBeMovedIntoTheBody() {
        String a = WebhookSignature.header(List.of(SECRET), Instant.ofEpochSecond(12), "3.x");
        String b = WebhookSignature.header(List.of(SECRET), Instant.ofEpochSecond(1), "23.x");

        assertThat(v1(a)).isNotEqualTo(v1(b));
    }

    @ParameterizedTest
    @ValueSource(strings = {"whsec_tesT", "whsec_test ", "whsec_tes", "WHSEC_TEST"})
    void anotherSecretChangesTheSignature(String secret) {
        assertThat(v1(WebhookSignature.header(List.of(bytes(secret)), AT, BODY))).isNotEqualTo(v1(header));
    }

    @Test
    void refusesAnEmptySecret() {
        assertThatThrownBy(() -> WebhookSignature.header(List.of(new byte[0]), AT, BODY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ignoresSubSecondPrecision() {
        assertThat(WebhookSignature.header(List.of(SECRET), AT.plusMillis(999), BODY)).isEqualTo(header);
    }

    @Test
    void hasAFixedShapeWhateverTheBody() {
        String nasty = "a,v1=deadbeef,t=0\nb";

        assertThat(WebhookSignature.header(List.of(SECRET), AT, nasty)).matches("t=1765000000,v1=[0-9a-f]{64}");
    }

    @Test
    void signsWithEachRotatedSecretIndependently() {
        byte[] next = bytes("whsec_next");
        String both = WebhookSignature.header(List.of(next, SECRET), AT, BODY);

        assertThat(both.split(",")).containsExactly("t=1765000000",
                "v1=" + WebhookSignature.hmac(next, "1765000000." + BODY), v1Part(header));
    }

    @Test
    void producesUnrelatedSignaturesForManyBodies() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 2_000; i++) {
            seen.add(v1(WebhookSignature.header(List.of(SECRET), AT, "{\"n\":" + i + "}")));
        }

        assertThat(seen).hasSize(2_000);
    }

    @Test
    void doesNotKeepAReferenceToTheSecret() {
        byte[] secret = SECRET.clone();
        String before = WebhookSignature.header(List.of(secret), AT, BODY);
        Arrays.fill(secret, (byte) 0);

        assertThat(before).isEqualTo(header);
    }

    private static String v1(String header) {
        return v1Part(header).substring(3);
    }

    private static String v1Part(String header) {
        return header.split(",")[1];
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
