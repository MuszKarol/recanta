package io.github.muszkarol.recanta.trace.receipt;

/** Ed25519 signing key for answer receipts. */
public interface ReceiptSigner {

    String keyId();

    byte[] sign(byte[] input);

    /** Raw 32-byte Ed25519 public key. */
    byte[] publicKey();
}
