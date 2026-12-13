package io.github.muszkarol.recanta.revocations.domain;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signature header for webhook bodies: {@code t=<unix seconds>,v1=<hex HMAC-SHA256 of "t.body">}, one {@code v1}
 * per valid secret so receivers keep working while a secret is rotated.
 */
public final class WebhookSignature {

    public static final String HEADER = "Recanta-Signature";

    private WebhookSignature() {}

    public static String header(List<byte[]> secrets, Instant at, String body) {
        if (secrets.isEmpty()) {
            throw new IllegalArgumentException("At least one secret is needed");
        }
        long t = at.getEpochSecond();
        return "t=" + t + "," + secrets.stream().map(s -> "v1=" + hmac(s, t + "." + body))
                .collect(Collectors.joining(","));
    }

    static String hmac(byte[] secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }
}
