package io.github.muszkarol.recanta.sdk;

import io.github.muszkarol.recanta.sdk.model.Revocation;
import io.github.muszkarol.recanta.sdk.model.WebhookEvent;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Checks the {@code Recanta-Signature} header of revocation webhooks and parses the body. Verify the raw body
 * exactly as received, before any JSON parsing. Pass both secrets while rotating.
 */
public final class WebhookVerifier {

    public static final String SIGNATURE_HEADER = "Recanta-Signature";
    public static final String INVALID_SIGNATURE = "INVALID_SIGNATURE";

    private final List<byte[]> secrets;
    private final Duration tolerance;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    public WebhookVerifier(String... secrets) {
        this(List.of(secrets), Duration.ofMinutes(5), Clock.systemUTC());
    }

    /** @param tolerance how far the signed timestamp may be from now, which bounds replays */
    public WebhookVerifier(List<String> secrets, Duration tolerance, Clock clock) {
        if (secrets.isEmpty()) {
            throw new IllegalArgumentException("At least one webhook secret is needed");
        }
        List<byte[]> keys = new ArrayList<>();
        for (String secret : secrets) {
            if (Objects.requireNonNull(secret).isEmpty()) {
                throw new IllegalArgumentException("Webhook secrets must not be empty");
            }
            keys.add(secret.getBytes(StandardCharsets.UTF_8));
        }
        this.secrets = List.copyOf(keys);
        this.tolerance = tolerance;
        this.clock = clock;
    }

    /** Returns the event, or throws {@link RecantaException} with code {@value #INVALID_SIGNATURE}. */
    public WebhookEvent verify(String signatureHeader, String body) {
        long timestamp = -1;
        List<String> signatures = new ArrayList<>();
        for (String part : (signatureHeader == null ? "" : signatureHeader).split(",")) {
            int eq = part.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String key = part.substring(0, eq).trim();
            String value = part.substring(eq + 1).trim();
            if (key.equals("t")) {
                timestamp = parse(value);
            } else if (key.equals("v1")) {
                signatures.add(value);
            }
        }
        if (timestamp < 0 || signatures.isEmpty()) {
            throw invalid("Malformed signature header");
        }
        if (Math.abs(clock.instant().getEpochSecond() - timestamp) > tolerance.toSeconds()) {
            throw invalid("Signature timestamp outside the tolerance");
        }
        byte[] signed = (timestamp + "." + body).getBytes(StandardCharsets.UTF_8);
        boolean match = false;
        for (byte[] secret : secrets) {
            byte[] expected = hmac(secret, signed);
            for (String candidate : signatures) {
                match |= MessageDigest.isEqual(expected, hex(candidate));
            }
        }
        if (!match) {
            throw invalid("No signature matches");
        }
        return parseEvent(body);
    }

    private WebhookEvent parseEvent(String body) {
        JsonNode root = json.readTree(body);
        JsonNode revocation = root.path("revocation");
        if (revocation instanceof ObjectNode node && !node.has("status")) {
            node.put("status", "ISSUED");
        }
        return new WebhookEvent(root.path("event").asString(), root.path("deliveryId").asString(),
                json.treeToValue(revocation, Revocation.class));
    }

    private static long parse(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static byte[] hex(String value) {
        try {
            return HexFormat.of().parseHex(value);
        } catch (IllegalArgumentException e) {
            return new byte[0];
        }
    }

    private static byte[] hmac(byte[] secret, byte[] payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(payload);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    private static RecantaException invalid(String message) {
        return new RecantaException(401, INVALID_SIGNATURE, message);
    }
}
