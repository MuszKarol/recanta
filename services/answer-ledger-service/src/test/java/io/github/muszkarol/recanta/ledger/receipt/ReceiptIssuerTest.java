package io.github.muszkarol.recanta.ledger.receipt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ReceiptIssuerTest {

    private final LocalEd25519Signer signer = LocalEd25519Signer.generate("test-1");
    private final ReceiptIssuer issuer = new ReceiptIssuer(signer, JsonMapper.builder().build());
    private final ReceiptClaims claims = new ReceiptClaims("recanta", "ans_1", "acme", "support-bot", "c".repeat(64),
            List.of("chk_1"), 1_795_000_000L);

    @Test
    void issuesVerifiableCompactJws() {
        String receipt = issuer.issue(claims);

        assertThat(receipt.split("\\.")).hasSize(3);
        String header = new String(Base64.getUrlDecoder().decode(receipt.split("\\.")[0]));
        assertThat(header).contains("\"alg\":\"EdDSA\"").contains("\"kid\":\"test-1\"");
        assertThat(issuer.verify(receipt, signer.publicKey())).isEqualTo(claims);
    }

    @Test
    void rejectsTamperedPayloadAndOtherKeys() {
        String receipt = issuer.issue(claims);
        String[] parts = receipt.split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                new String(Base64.getUrlDecoder().decode(parts[1])).replace("ans_1", "ans_2").getBytes());

        assertThatThrownBy(() -> issuer.verify(parts[0] + "." + forgedPayload + "." + parts[2], signer.publicKey()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> issuer.verify(receipt, LocalEd25519Signer.generate("other").publicKey()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void publishesTheKeyAsJwk() {
        @SuppressWarnings("unchecked")
        var jwk = ((List<Map<String, Object>>) issuer.jwks().get("keys")).getFirst();

        assertThat(jwk).containsEntry("kty", "OKP").containsEntry("crv", "Ed25519").containsEntry("kid", "test-1");
        assertThat(Base64.getUrlDecoder().decode((String) jwk.get("x"))).isEqualTo(signer.publicKey());
    }

    @Test
    void loadsConfiguredKeys() throws Exception {
        var pair = java.security.KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var configured = LocalEd25519Signer.fromBase64("cfg-1",
                Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),
                Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
        var configuredIssuer = new ReceiptIssuer(configured, JsonMapper.builder().build());

        assertThat(configured.publicKey()).hasSize(32);
        assertThat(configuredIssuer.verify(configuredIssuer.issue(claims), configured.publicKey())).isEqualTo(claims);
    }
}
