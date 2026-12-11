package io.github.muszkarol.recanta.cleaning.clean;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 64-bit SimHash (Charikar) with every word occurrence as a feature. Word features keep small edits of short
 * documents within a few bits, where shingles would move many. The fingerprint is split into four 16-bit bands, so
 * any two fingerprints within distance 3 share a band.
 */
public final class SimHash {

    public static final int BANDS = 4;
    /** Below this many words a fingerprint says little and is not compared. */
    public static final int MIN_WORDS = 20;

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");

    private SimHash() {}

    public static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        Matcher m = WORD.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            words.add(m.group());
        }
        return words;
    }

    public static long of(List<String> words) {
        int[] weights = new int[64];
        for (String word : words) {
            long h = hash(word);
            for (int bit = 0; bit < 64; bit++) {
                weights[bit] += ((h >>> bit) & 1L) == 1L ? 1 : -1;
            }
        }
        long fingerprint = 0;
        for (int bit = 0; bit < 64; bit++) {
            if (weights[bit] > 0) {
                fingerprint |= 1L << bit;
            }
        }
        return fingerprint;
    }

    public static int distance(long a, long b) {
        return Long.bitCount(a ^ b);
    }

    public static int band(long fingerprint, int index) {
        return (int) ((fingerprint >>> (16 * index)) & 0xFFFF);
    }

    /** FNV-1a followed by the SplitMix64 finalizer, so similar shingles spread over all bits. */
    static long hash(String s) {
        long h = 0xcbf29ce484222325L;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            h ^= b & 0xff;
            h *= 0x100000001b3L;
        }
        h ^= h >>> 30;
        h *= 0xbf58476d1ce4e5b9L;
        h ^= h >>> 27;
        h *= 0x94d049bb133111ebL;
        return h ^ (h >>> 31);
    }
}
