package io.github.muszkarol.recanta.notifications.domain;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Read-confirmation links: the token is an HMAC of the notification id, so the link works without a login. */
public class ReadLinks {

    private final byte[] secret;
    private final String publicUrl;

    public ReadLinks(String secret, String publicUrl) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalArgumentException("Read link secret must have at least 32 characters");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.publicUrl = publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
    }

    public String link(String notificationId) {
        return publicUrl + "/api/notifications/" + notificationId + "/read?token=" + token(notificationId);
    }

    public boolean valid(String notificationId, String token) {
        return MessageDigest.isEqual(token(notificationId).getBytes(StandardCharsets.US_ASCII),
                token.getBytes(StandardCharsets.US_ASCII));
    }

    String token(String notificationId) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(notificationId.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
