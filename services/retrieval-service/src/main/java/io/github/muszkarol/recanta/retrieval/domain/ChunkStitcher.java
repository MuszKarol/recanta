package io.github.muszkarol.recanta.retrieval.domain;

import java.util.List;

/** Rebuilds a document from ordered chunks by dropping the overlap each chunk repeats from its predecessor. */
public final class ChunkStitcher {

    private static final int MIN_OVERLAP = 8;

    private ChunkStitcher() {}

    public static String stitch(List<String> chunks) {
        StringBuilder out = new StringBuilder();
        String previous = null;
        for (String chunk : chunks) {
            if (previous == null) {
                out.append(chunk);
            } else {
                int overlap = overlap(previous, chunk);
                String rest = chunk.substring(overlap).stripLeading();
                if (!rest.isEmpty()) {
                    out.append(overlap > 0 ? " " : "\n\n").append(rest);
                }
            }
            previous = chunk;
        }
        return out.toString();
    }

    static int overlap(String previous, String next) {
        int max = Math.min(previous.length(), next.length());
        for (int k = max; k >= MIN_OVERLAP; k--) {
            boolean atWordEnd = k == next.length() || Character.isWhitespace(next.charAt(k));
            if (atWordEnd && previous.endsWith(next.substring(0, k))) {
                return k;
            }
        }
        return 0;
    }
}
