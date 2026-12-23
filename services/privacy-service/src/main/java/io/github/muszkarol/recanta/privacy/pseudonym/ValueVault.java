package io.github.muszkarol.recanta.privacy.pseudonym;

/** Envelope encryption of original values; only the re-identification role may call {@link #decrypt}. */
public interface ValueVault {

    String encrypt(String tenantId, String plaintext);

    String decrypt(String tenantId, String ciphertext);
}
