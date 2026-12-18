package io.github.muszkarol.recanta.indexing.chunking;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Splits on paragraphs, then sentences, then words, packing pieces up to {@code maxChars} with a word overlap.
 * Splits happen only at whitespace, so pseudonym markers such as {@code [PESEL:tok_...]} stay whole.
 */
public class RecursiveChunker {

    private static final Pattern PARAGRAPH = Pattern.compile("\\n\\s*\\n");
    private static final Pattern SENTENCE = Pattern.compile("(?<=[.!?])\\s+");
    private static final Pattern WORD = Pattern.compile("\\s+");

    private final int maxChars;
    private final int overlapChars;

    public RecursiveChunker(int maxChars, int overlapChars) {
        if (maxChars < 100 || overlapChars < 0 || overlapChars >= maxChars / 2) {
            throw new IllegalArgumentException("Invalid chunk size " + maxChars + " / overlap " + overlapChars);
        }
        this.maxChars = maxChars;
        this.overlapChars = overlapChars;
    }

    /** Strategy names stored on spaces, e.g. {@code recursive-800}. */
    public static RecursiveChunker forStrategy(String strategy) {
        if (strategy.startsWith("recursive-")) {
            int size = Integer.parseInt(strategy.substring("recursive-".length()));
            return new RecursiveChunker(size, size / 8);
        }
        throw new IllegalArgumentException("Unknown chunking strategy: " + strategy);
    }

    public List<Chunk> split(String text) {
        List<String> pieces = new ArrayList<>();
        for (String paragraph : PARAGRAPH.split(text.strip())) {
            explode(paragraph.strip(), 0, pieces);
        }
        List<Chunk> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String piece : pieces) {
            if (!current.isEmpty() && current.length() + 1 + piece.length() > maxChars) {
                chunks.add(chunk(chunks.size(), current.toString()));
                String overlap = overlapTail(current.toString());
                current = new StringBuilder(overlap.length() + 1 + piece.length() > maxChars ? "" : overlap);
            }
            if (!current.isEmpty()) {
                current.append(' ');
            }
            current.append(piece);
        }
        if (!current.toString().isBlank()) {
            chunks.add(chunk(chunks.size(), current.toString()));
        }
        return chunks;
    }

    private void explode(String text, int level, List<String> out) {
        if (text.isEmpty()) {
            return;
        }
        if (text.length() <= maxChars || level > 1) {
            if (text.length() <= maxChars) {
                out.add(text);
            } else {
                for (String word : WORD.split(text)) {
                    slice(word, out);
                }
            }
            return;
        }
        Pattern splitter = level == 0 ? SENTENCE : WORD;
        for (String part : splitter.split(text)) {
            explode(part.strip(), level + 1, out);
        }
    }

    /** Cuts a word longer than a chunk into chunk-sized pieces, never between the halves of a surrogate pair. */
    private void slice(String word, List<String> out) {
        int start = 0;
        while (start < word.length()) {
            int end = Math.min(word.length(), start + maxChars);
            if (end < word.length() && Character.isHighSurrogate(word.charAt(end - 1))) {
                end--;
            }
            out.add(word.substring(start, end));
            start = end;
        }
    }

    private String overlapTail(String chunk) {
        if (overlapChars == 0 || chunk.length() <= overlapChars) {
            return overlapChars == 0 ? "" : chunk;
        }
        int start = chunk.indexOf(' ', chunk.length() - overlapChars);
        return start < 0 ? "" : chunk.substring(start + 1);
    }

    private static Chunk chunk(int position, String text) {
        String t = text.strip();
        return new Chunk(position, t, Math.max(1, t.length() / 4));
    }
}
