package io.github.muszkarol.recanta.privacy.pseudonym;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class LocalCryptoTest {

    private final LocalCrypto crypto = new LocalCrypto("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Test
    void tokensAreStablePerTenantAndDifferAcrossTenants() {
        String a = crypto.token("acme", "PESEL:44051401359");

        assertThat(a).matches("tok_[0-9a-f]{20}").isEqualTo(crypto.token("acme", "PESEL:44051401359"));
        assertThat(crypto.token("globex", "PESEL:44051401359")).isNotEqualTo(a);
    }

    @Test
    void encryptionIsBoundToTenant() {
        String ct = crypto.encrypt("acme", "44051401359");

        assertThat(ct).doesNotContain("44051401359");
        assertThat(crypto.decrypt("acme", ct)).isEqualTo("44051401359");
        assertThatThrownBy(() -> crypto.decrypt("globex", ct)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsShortKey() {
        assertThatThrownBy(() -> new LocalCrypto(new byte[8])).isInstanceOf(IllegalArgumentException.class);
    }
}
