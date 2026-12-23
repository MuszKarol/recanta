package io.github.muszkarol.recanta.commons.context;

import java.security.SecureRandom;
import java.time.Instant;

/** Time-ordered, prefixed identifiers such as {@code rcl_01J9Z1...} (ULID body, Crockford base32). */
public final class Ids {

    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private Ids() {}

    public static String newId(String prefix) {
        return newId(prefix, Instant.now());
    }

    public static String newId(String prefix, Instant at) {
        return prefix + "_" + ulid(at.toEpochMilli());
    }

    static String ulid(long millis) {
        char[] out = new char[26];
        long time = millis;
        for (int i = 9; i >= 0; i--) {
            out[i] = ALPHABET[(int) (time & 31)];
            time >>>= 5;
        }
        byte[] random = new byte[10];
        RANDOM.nextBytes(random);
        int buffer = 0;
        int bits = 0;
        int pos = 10;
        for (byte b : random) {
            buffer = (buffer << 8) | (b & 0xff);
            bits += 8;
            while (bits >= 5) {
                out[pos++] = ALPHABET[(buffer >>> (bits - 5)) & 31];
                bits -= 5;
            }
        }
        return new String(out);
    }
}
