package io.github.muszkarol.recanta.revocations.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SecretCipherTest {

    final SecretCipher cipher = new SecretCipher(new byte[32]);
    final byte[] plain = "whsec_abc".getBytes(StandardCharsets.UTF_8);

    @Test
    void roundTripsWithFreshNonces() {
        byte[] aad = "acme/bot".getBytes(StandardCharsets.UTF_8);
        byte[] a = cipher.encrypt(plain, aad);

        assertThat(cipher.decrypt(a, aad)).isEqualTo(plain);
        assertThat(cipher.encrypt(plain, aad)).isNotEqualTo(a);
    }

    @Test
    void bindsTheSecretToItsAgent() {
        byte[] sealed = cipher.encrypt(plain, "acme/bot".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> cipher.decrypt(sealed, "acme/other".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsShortKeys() {
        assertThatThrownBy(() -> new SecretCipher(new byte[16])).isInstanceOf(IllegalArgumentException.class);
    }
}
