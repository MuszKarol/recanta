package io.github.muszkarol.recanta.revocations.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class SecretCipherSecurityTest {

    private static final byte[] AAD = bytes("acme/bot");
    private static final byte[] PLAIN = bytes("whsec_0123456789abcdef");

    private final byte[] key = filled(32, 3);
    private final SecretCipher cipher = new SecretCipher(key);
    private final byte[] sealed = cipher.encrypt(PLAIN, AAD);

    @Test
    void roundTripsAndHidesThePlaintext() {
        assertThat(cipher.decrypt(sealed, AAD)).isEqualTo(PLAIN);
        assertThat(new String(sealed, StandardCharsets.ISO_8859_1)).doesNotContain("whsec_");
        assertThat(sealed).hasSize(12 + PLAIN.length + 16);
    }

    @Test
    void roundTripsEmptyAndLargeSecrets() {
        byte[] large = filled(64 * 1024, 1);

        assertThat(cipher.decrypt(cipher.encrypt(new byte[0], AAD), AAD)).isEmpty();
        assertThat(cipher.decrypt(cipher.encrypt(large, AAD), AAD)).isEqualTo(large);
    }

    @Test
    void neverReusesANonce() {
        Set<String> nonces = new HashSet<>();
        for (int i = 0; i < 2_000; i++) {
            nonces.add(HexFormat.of().formatHex(cipher.encrypt(PLAIN, AAD), 0, 12));
        }

        assertThat(nonces).hasSize(2_000);
    }

    @ParameterizedTest
    @ValueSource(strings = {"acme/other", "globex/bot", "ACME/bot", "acme/bot ", "acme", "", "acme/bot/x"})
    void bindsTheSecretToItsTenantAndAgent(String aad) {
        assertThatThrownBy(() -> cipher.decrypt(sealed, bytes(aad))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void detectsAFlipOfAnyBit() {
        for (int i = 0; i < sealed.length; i++) {
            for (int bit = 0; bit < 8; bit++) {
                byte[] tampered = sealed.clone();
                tampered[i] ^= (byte) (1 << bit);

                assertThatThrownBy(() -> cipher.decrypt(tampered, AAD)).as("byte %d bit %d", i, bit)
                        .isInstanceOf(IllegalStateException.class);
            }
        }
    }

    @Test
    void detectsTruncationAndAppendedBytes() {
        IntStream.range(12, sealed.length).forEach(len ->
                assertThatThrownBy(() -> cipher.decrypt(Arrays.copyOf(sealed, len), AAD)).as("length %d", len)
                        .isInstanceOf(IllegalStateException.class));
        assertThatThrownBy(() -> cipher.decrypt(Arrays.copyOf(sealed, sealed.length + 1), AAD))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesStoredValuesShorterThanTheNonce() {
        IntStream.range(0, 12).forEach(len ->
                assertThatThrownBy(() -> cipher.decrypt(new byte[len], AAD)).as("length %d", len)
                        .isInstanceOf(IllegalArgumentException.class));
    }

    @Test
    void anotherKeyCannotDecrypt() {
        assertThatThrownBy(() -> new SecretCipher(filled(32, 4)).decrypt(sealed, AAD))
                .isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 16, 24, 31, 33, 64})
    void acceptsOnlyAes256Keys(int length) {
        assertThatThrownBy(() -> new SecretCipher(new byte[length])).isInstanceOf(IllegalArgumentException.class);
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] filled(int length, int value) {
        byte[] bytes = new byte[length];
        Arrays.fill(bytes, (byte) value);
        return bytes;
    }
}
