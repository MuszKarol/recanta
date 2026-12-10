package io.github.muszkarol.recanta.commons.hash;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/** SHA-256 hash chain: each hash covers the previous one, so tampering breaks every later link. */
public final class HashChain {

    public static final String GENESIS = "0".repeat(64);

    private HashChain() {}

    public static String link(String previousHash, String canonicalRecord) {
        return sha256Hex(previousHash + "\n" + canonicalRecord);
    }

    public static String sha256Hex(String value) {
        return sha256Hex(value.getBytes(StandardCharsets.UTF_8));
    }

    public static String sha256Hex(byte[] value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /** Returns the index of the first broken link, or -1 when the chain is intact. */
    public static int firstBrokenLink(String startHash, List<String> records, List<String> hashes) {
        if (records.size() != hashes.size()) {
            throw new IllegalArgumentException("records and hashes differ in length");
        }
        String previous = startHash;
        for (int i = 0; i < records.size(); i++) {
            String expected = link(previous, records.get(i));
            if (!expected.equals(hashes.get(i))) {
                return i;
            }
            previous = expected;
        }
        return -1;
    }
}
