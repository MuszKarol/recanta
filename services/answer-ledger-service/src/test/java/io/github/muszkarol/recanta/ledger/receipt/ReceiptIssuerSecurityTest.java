package io.github.muszkarol.recanta.ledger.receipt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

@Tag("extended")
@Tag("security")
class ReceiptIssuerSecurityTest {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();

    private final LocalEd25519Signer signer = LocalEd25519Signer.generate("k1");
    private final ReceiptIssuer issuer = new ReceiptIssuer(signer, JsonMapper.builder().build());
    private final ReceiptClaims claims = new ReceiptClaims("recanta", "ans_1", "acme", "support-bot", "c".repeat(64),
            List.of("chk_1", "chk_2"), 1_795_000_000L);
    private final String receipt = issuer.issue(claims);
    private final String[] parts = receipt.split("\\.");

    @Test
    void verifiesItsOwnReceipts() {
        assertThat(issuer.verify(receipt, signer.publicKey())).isEqualTo(claims);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ans_1:ans_2", "acme:globex", "support-bot:other-bot", "chk_2:chk_9",
            "1795000000:1795000001", "recanta:attacker"})
    void detectsAnyChangedClaim(String change) {
        String[] swap = change.split(":");
        String payload = new String(B64D.decode(parts[1]), StandardCharsets.UTF_8).replace(swap[0], swap[1]);
        String forged = parts[0] + "." + B64.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "." + parts[2];

        assertThatThrownBy(() -> issuer.verify(forged, signer.publicKey())).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"alg\":\"none\",\"typ\":\"recanta-receipt+jws\",\"kid\":\"k1\"}",
            "{\"alg\":\"HS256\",\"typ\":\"recanta-receipt+jws\",\"kid\":\"k1\"}",
            "{\"alg\":\"EdDSA\",\"typ\":\"JWT\",\"kid\":\"k1\"}",
            "{\"alg\":\"EdDSA\",\"typ\":\"recanta-receipt+jws\",\"kid\":\"other\"}"})
    void detectsAChangedHeader(String header) {
        String forged = B64.encodeToString(header.getBytes(StandardCharsets.UTF_8)) + "." + parts[1] + "." + parts[2];

        assertThatThrownBy(() -> issuer.verify(forged, signer.publicKey())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void detectsAFlipOfAnySignatureBit() {
        byte[] signature = B64D.decode(parts[2]);
        for (int i = 0; i < signature.length; i++) {
            for (int bit = 0; bit < 8; bit++) {
                byte[] tampered = signature.clone();
                tampered[i] ^= (byte) (1 << bit);
                String forged = parts[0] + "." + parts[1] + "." + B64.encodeToString(tampered);

                assertThatThrownBy(() -> issuer.verify(forged, signer.publicKey())).as("byte %d bit %d", i, bit)
                        .isInstanceOf(IllegalArgumentException.class);
            }
        }
    }

    @Test
    void refusesUnsignedAndStrippedReceipts() {
        for (String forged : List.of(parts[0] + "." + parts[1] + ".", parts[0] + "." + parts[1],
                parts[0] + "." + parts[1] + "." + B64.encodeToString(new byte[64]),
                parts[0] + "." + parts[1] + "." + B64.encodeToString(Arrays.copyOf(B64D.decode(parts[2]), 32)))) {
            assertThatThrownBy(() -> issuer.verify(forged, signer.publicKey())).as(forged)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ".", "..", "...", "a.b", "a.b.c.d", "not a receipt", "%%%.%%%.%%%"})
    void refusesMalformedReceipts(String value) {
        assertThatThrownBy(() -> issuer.verify(value, signer.publicKey())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesReceiptsWithExtraSegments() {
        for (String forged : List.of(receipt + ".", receipt + "..", receipt + ".x", "." + receipt)) {
            assertThatThrownBy(() -> issuer.verify(forged, signer.publicKey())).as(forged)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void refusesOtherAndBrokenKeys() {
        byte[] key = signer.publicKey();
        byte[] flipped = key.clone();
        flipped[0] ^= 1;

        for (byte[] other : List.of(LocalEd25519Signer.generate("k2").publicKey(), flipped, new byte[32],
                Arrays.copyOf(key, 31), Arrays.copyOf(key, 33), new byte[0])) {
            assertThatThrownBy(() -> issuer.verify(receipt, other)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void signsEveryReceiptFreshlyButDeterministically() {
        assertThat(issuer.issue(claims)).isEqualTo(receipt);
        assertThat(issuer.issue(new ReceiptClaims("recanta", "ans_2", "acme", "support-bot", "c".repeat(64),
                List.of("chk_1", "chk_2"), 1_795_000_000L))).isNotEqualTo(receipt);
    }
}
