package io.github.muszkarol.recanta.ledger.receipt;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Base64;
import java.util.Map;
import org.springframework.web.client.RestClient;

/** Signs with an ed25519 transit key in OpenBao; the private key never leaves OpenBao. */
public class OpenBaoTransitSigner implements ReceiptSigner {

    record SignResponse(Map<String, String> data) {}

    record KeyInfo(@JsonProperty("latest_version") int latestVersion, Map<String, Map<String, Object>> keys) {}

    record KeyResponse(KeyInfo data) {}

    private final RestClient http;
    private final String keyName;
    private final byte[] publicKey;
    private final String keyId;

    public OpenBaoTransitSigner(RestClient http, String keyName) {
        this.http = http;
        this.keyName = keyName;
        KeyResponse response = http.get().uri("/v1/transit/keys/{key}", keyName).retrieve().body(KeyResponse.class);
        if (response == null || response.data() == null) {
            throw new IllegalStateException("OpenBao transit key " + keyName + " not found");
        }
        String version = String.valueOf(response.data().latestVersion());
        Object key = response.data().keys().getOrDefault(version, Map.of()).get("public_key");
        if (key == null) {
            throw new IllegalStateException("Transit key " + keyName + " is not an ed25519 key");
        }
        this.publicKey = Base64.getDecoder().decode(key.toString());
        this.keyId = keyName + ":" + version;
    }

    @Override
    public String keyId() {
        return keyId;
    }

    @Override
    public byte[] sign(byte[] input) {
        SignResponse response = http.post().uri("/v1/transit/sign/{key}", keyName)
                .body(Map.of("input", Base64.getEncoder().encodeToString(input)))
                .retrieve().body(SignResponse.class);
        if (response == null || response.data() == null || response.data().get("signature") == null) {
            throw new IllegalStateException("OpenBao returned no signature");
        }
        String signature = response.data().get("signature");
        return Base64.getDecoder().decode(signature.substring(signature.lastIndexOf(':') + 1));
    }

    @Override
    public byte[] publicKey() {
        return publicKey.clone();
    }
}
