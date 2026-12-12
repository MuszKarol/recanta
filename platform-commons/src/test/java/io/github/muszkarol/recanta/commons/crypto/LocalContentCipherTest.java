package io.github.muszkarol.recanta.commons.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class LocalContentCipherTest {

    private static final byte[] KEY = new byte[32];

    static {
        Arrays.fill(KEY, (byte) 7);
    }

    private final LocalContentCipher cipher = new LocalContentCipher(KEY, "answers");

    @Test
    void roundTripsWithinTheTenant() {
        String ct = cipher.encrypt("acme", "Ile dni urlopu przysługuje?");

        assertThat(ct).startsWith("local:v1:").doesNotContain("urlopu");
        assertThat(cipher.decrypt("acme", ct)).isEqualTo("Ile dni urlopu przysługuje?");
    }

    @Test
    void theSameTextEncryptsDifferentlyEachTime() {
        assertThat(cipher.encrypt("acme", "x")).isNotEqualTo(cipher.encrypt("acme", "x"));
    }

    @Test
    void anotherTenantCannotDecrypt() {
        String ct = cipher.encrypt("acme", "secret");

        assertThatThrownBy(() -> cipher.decrypt("globex", ct)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anotherPurposeCannotDecrypt() {
        String ct = cipher.encrypt("acme", "secret");

        assertThatThrownBy(() -> new LocalContentCipher(KEY, "remediation").decrypt("acme", ct))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsShortKeysAndForeignFormats() {
        assertThatThrownBy(() -> new LocalContentCipher(new byte[16], "answers"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cipher.decrypt("acme", "vault:v1:abc")).isInstanceOf(IllegalArgumentException.class);
    }
}
