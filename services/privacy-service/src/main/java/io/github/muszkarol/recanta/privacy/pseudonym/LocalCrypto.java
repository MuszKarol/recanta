package io.github.muszkarol.recanta.privacy.pseudonym;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * In-process HMAC-SHA256 pseudonyms and AES-GCM value encryption for development and tests.
 * Production uses OpenBao transit so keys never leave the vault.
 */
public class LocalCrypto implements Pseudonymizer, ValueVault {

    private static final int IV_BYTES = 12;

    private final byte[] hmacKey;
    private final SecretKeySpec aesKey;
    private final SecureRandom random = new SecureRandom();

    public LocalCrypto(byte[] masterKey) {
        if (masterKey.length < 32) {
            throw new IllegalArgumentException("Master key must have at least 32 bytes");
        }
        this.hmacKey = derive(masterKey, "pseudonym");
        this.aesKey = new SecretKeySpec(derive(masterKey, "vault"), "AES");
    }

    @Override
    public String token(String tenantId, String normalizedValue) {
        byte[] mac = hmac(hmacKey, tenantId + "\u0000" + normalizedValue);
        return "tok_" + HexFormat.of().formatHex(mac, 0, 10);
    }

    @Override
    public String encrypt(String tenantId, String plaintext) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(128, iv));
            cipher.updateAAD(tenantId.getBytes(StandardCharsets.UTF_8));
            byte[] ct = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            return "local:v1:" + Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + ct.length)
                    .put(iv).put(ct).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    @Override
    public String decrypt(String tenantId, String ciphertext) {
        if (!ciphertext.startsWith("local:v1:")) {
            throw new IllegalArgumentException("Unsupported ciphertext format");
        }
        try {
            byte[] all = Base64.getDecoder().decode(ciphertext.substring("local:v1:".length()));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(128, all, 0, IV_BYTES));
            cipher.updateAAD(tenantId.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Decryption failed", e);
        }
    }

    private static byte[] derive(byte[] master, String purpose) {
        return hmac(master, "recanta/" + purpose);
    }

    private static byte[] hmac(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC failed", e);
        }
    }
}
