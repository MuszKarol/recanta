package io.github.muszkarol.recanta.commons.crypto;

/** Encrypts stored content with a key of its tenant; the tenant is bound to the ciphertext. */
public interface ContentCipher {

    String encrypt(String tenantId, String plaintext);

    String decrypt(String tenantId, String ciphertext);
}
