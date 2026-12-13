package io.github.muszkarol.recanta.privacy.pseudonym;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import org.springframework.web.client.RestClient;

/**
 * OpenBao (Vault-compatible) transit engine: HMAC for pseudonyms, encrypt/decrypt for stored values.
 * One transit key per tenant, named {@code <prefix><tenantId>}.
 */
public class OpenBaoTransit implements Pseudonymizer, ValueVault {

    record Response(Map<String, String> data) {}

    private final RestClient http;
    private final String keyPrefix;

    public OpenBaoTransit(RestClient http, String keyPrefix) {
        this.http = http;
        this.keyPrefix = keyPrefix;
    }

    @Override
    public String token(String tenantId, String normalizedValue) {
        String hmac = call("hmac", tenantId, Map.of("input", b64(normalizedValue)), "hmac");
        byte[] raw = Base64.getDecoder().decode(hmac.substring(hmac.lastIndexOf(':') + 1));
        return "tok_" + HexFormat.of().formatHex(raw, 0, 10);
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
