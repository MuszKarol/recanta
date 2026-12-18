package io.github.muszkarol.recanta.commons.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class LocalContentCipherSecurityTest {

    private static final String PREFIX = "local:v1:";

    private final byte[] key = filled(32, 7);
    private final LocalContentCipher cipher = new LocalContentCipher(key, "answers");

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "a", "Zażółć gęślą jaźń", "emoji \uD83D\uDD12 text", "line\nbreak\r\n",
            "\u0000nul", "{\"json\":true}", "<script>alert(1)</script>", "local:v1:looks-like-a-ciphertext"})
    void roundTripsAnyText(String plain) {
        assertThat(cipher.decrypt("acme", cipher.encrypt("acme", plain))).isEqualTo(plain);
    }

    @Test
    void roundTripsLargeText() {
        String plain = "x".repeat(1 << 20);

        assertThat(cipher.decrypt("acme", cipher.encrypt("acme", plain))).isEqualTo(plain);
    }

    @Test
    void neverRevealsThePlaintextOrItsLength() {
        String a = cipher.encrypt("acme", "short");
        String b = cipher.encrypt("acme", "short");

        assertThat(a).doesNotContain("short").isNotEqualTo(b);
        assertThat(new String(payload(a), StandardCharsets.ISO_8859_1)).doesNotContain("short");
    }

    @Test
    void usesAFreshNonceEveryTime() {
        Set<String> nonces = new HashSet<>();
        for (int i = 0; i < 2_000; i++) {
            nonces.add(Base64.getEncoder().encodeToString(Arrays.copyOf(payload(cipher.encrypt("acme", "x")), 12)));
        }

        assertThat(nonces).hasSize(2_000);
    }

    @ParameterizedTest
    @ValueSource(strings = {"globex", "ACME", "acme ", " acme", "acme\u0000", "", "acme/answers", "acm"})
    void anotherTenantCannotDecrypt(String tenant) {
        String ct = cipher.encrypt("acme", "secret");

        assertThatThrownBy(() -> cipher.decrypt(tenant, ct)).isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"remediation", "Answers", "answers ", "", "answers/acme"})
    void anotherPurposeCannotDecrypt(String purpose) {
        String ct = cipher.encrypt("acme", "secret");

        assertThatThrownBy(() -> new LocalContentCipher(key, purpose).decrypt("acme", ct))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void slashesInPurposeAndTenantCannotBeShiftedAround() {
        LocalContentCipher left = new LocalContentCipher(key, "a/b");
        LocalContentCipher right = new LocalContentCipher(key, "a");
        String ct = left.encrypt("c", "secret");

        assertThatThrownBy(() -> right.decrypt("b/c", ct)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anotherMasterKeyCannotDecrypt() {
        String ct = cipher.encrypt("acme", "secret");

        assertThatThrownBy(() -> new LocalContentCipher(filled(32, 8), "answers").decrypt("acme", ct))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new LocalContentCipher(filled(64, 7), "answers").decrypt("acme", ct))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void detectsAFlipOfAnyBit() {
        byte[] sealed = payload(cipher.encrypt("acme", "a confidential answer"));
        for (int i = 0; i < sealed.length; i++) {
            for (int bit = 0; bit < 8; bit++) {
                byte[] tampered = sealed.clone();
                tampered[i] ^= (byte) (1 << bit);
                String forged = PREFIX + Base64.getEncoder().encodeToString(tampered);

                assertThatThrownBy(() -> cipher.decrypt("acme", forged))
                        .as("byte %d bit %d", i, bit).isInstanceOf(IllegalStateException.class);
            }
        }
    }

    @Test
    void detectsTruncationAndAppendedBytes() {
        byte[] sealed = payload(cipher.encrypt("acme", "a confidential answer"));
        IntStream.range(12, sealed.length).forEach(len -> {
            String forged = PREFIX + Base64.getEncoder().encodeToString(Arrays.copyOf(sealed, len));
            assertThatThrownBy(() -> cipher.decrypt("acme", forged)).as("length %d", len)
                    .isInstanceOf(IllegalStateException.class);
        });
        String longer = PREFIX + Base64.getEncoder().encodeToString(Arrays.copyOf(sealed, sealed.length + 1));
        assertThatThrownBy(() -> cipher.decrypt("acme", longer)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesCiphertextsShorterThanTheNonce() {
        IntStream.range(0, 12).forEach(len -> {
            String forged = PREFIX + Base64.getEncoder().encodeToString(new byte[len]);
            assertThatThrownBy(() -> cipher.decrypt("acme", forged)).as("length %d", len)
                    .isInstanceOf(IllegalArgumentException.class);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "local:v2:AAAA", "LOCAL:v1:AAAA", " local:v1:AAAA", "vault:v1:AAAA", "plain text",
            "local:v1:not base64!", "local:v1:%%%%"})
    void refusesForeignOrBrokenFormats(String ciphertext) {
        assertThatThrownBy(() -> cipher.decrypt("acme", ciphertext)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void keepsItsOwnCopyOfTheMasterKey() {
        byte[] external = filled(32, 9);
        LocalContentCipher own = new LocalContentCipher(external, "answers");
        String ct = own.encrypt("acme", "secret");
        Arrays.fill(external, (byte) 0);

        assertThat(own.decrypt("acme", ct)).isEqualTo("secret");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 16, 24, 31})
    void refusesWeakMasterKeys(int length) {
        assertThatThrownBy(() -> new LocalContentCipher(new byte[length], "answers"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static byte[] payload(String ciphertext) {
        return Base64.getDecoder().decode(ciphertext.substring(PREFIX.length()));
    }

    private static byte[] filled(int length, int value) {
        byte[] bytes = new byte[length];
        Arrays.fill(bytes, (byte) value);
        return bytes;
    }
}
