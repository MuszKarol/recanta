package io.github.muszkarol.recanta.commons.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM with one key per tenant derived from a master key, for development and tests.
 * Production uses OpenBao transit, so keys never leave the vault.
 */
public class LocalContentCipher implements ContentCipher {

    private static final String PREFIX = "local:v1:";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final byte[] masterKey;
    private final String purpose;
    private final SecureRandom random = new SecureRandom();

    /** @param purpose separates keys of different uses derived from the same master key */
    public LocalContentCipher(byte[] masterKey, String purpose) {
        if (masterKey.length < 32) {
            throw new IllegalArgumentException("Master key must have at least 32 bytes");
        }
        this.masterKey = masterKey.clone();
        this.purpose = purpose;
    }

    public static LocalContentCipher fromBase64(String masterKey, String purpose) {
        return new LocalContentCipher(Base64.getDecoder().decode(masterKey), purpose);
    }

    @Override
    public String encrypt(String tenantId, String plaintext) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(tenantId), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(tenantId.getBytes(StandardCharsets.UTF_8));
            byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return PREFIX + Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + ct.length)
                    .put(iv).put(ct).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    @Override
    public String decrypt(String tenantId, String ciphertext) {
        if (!ciphertext.startsWith(PREFIX)) {
            throw new IllegalArgumentException("Unsupported ciphertext format");
        }
        try {
            byte[] all = Base64.getDecoder().decode(ciphertext.substring(PREFIX.length()));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(tenantId), new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
            cipher.updateAAD(tenantId.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Decryption failed", e);
        }
    }

    private SecretKeySpec key(String tenantId) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(masterKey, "HmacSHA256"));
        byte[] derived = mac.doFinal(("recanta/" + purpose + "/" + tenantId).getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(derived, "AES");
    }
}
