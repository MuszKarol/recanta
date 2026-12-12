package io.github.muszkarol.recanta.commons.crypto;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import org.springframework.web.client.RestClient;

/**
 * OpenBao (Vault-compatible) transit encryption with one key per tenant, named {@code <prefix><tenantId>}, so a
 * ciphertext only decrypts for its tenant.
 */
public class OpenBaoContentCipher implements ContentCipher {

    record Response(Map<String, String> data) {}

    private final RestClient http;
    private final String keyPrefix;

    public OpenBaoContentCipher(RestClient http, String keyPrefix) {
        this.http = http;
        this.keyPrefix = keyPrefix;
    }

    @Override
    public String encrypt(String tenantId, String plaintext) {
        return call("encrypt", tenantId, Map.of("plaintext", b64(plaintext)), "ciphertext");
    }

    @Override
    public String decrypt(String tenantId, String ciphertext) {
        String plain = call("decrypt", tenantId, Map.of("ciphertext", ciphertext), "plaintext");
        return new String(Base64.getDecoder().decode(plain), StandardCharsets.UTF_8);
    }

    private String call(String operation, String tenantId, Map<String, String> body, String field) {
        Response response = http.post().uri("/v1/transit/{op}/{key}", operation, keyPrefix + tenantId)
                .body(body).retrieve().body(Response.class);
        if (response == null || response.data() == null || response.data().get(field) == null) {
            throw new IllegalStateException("OpenBao transit " + operation + " returned no " + field);
        }
        return response.data().get(field);
    }

    private static String b64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
