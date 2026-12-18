package io.github.muszkarol.recanta.steward.diff;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sentence-level diff of two versions. Sentences are aligned by their longest common subsequence; a removed and an
 * added sentence that share most of their words are reported as one rewritten sentence.
 */
public final class SentenceDiff {

    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?;:])\\s+|\\n+");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");
    private static final double PAIRING_SIMILARITY = 0.5;
    /** Above this many cells the quadratic alignment and pairing give way to set difference. */
    private static final long MAX_CELLS = 4_000_000L;

    private SentenceDiff() {}

    public static List<Change> diff(String before, String after) {
        List<String> a = sentences(before);
        List<String> b = sentences(after);
        int start = 0;
        while (start < a.size() && start < b.size() && key(a.get(start)).equals(key(b.get(start)))) {
            start++;
        }
        int endA = a.size();
        int endB = b.size();
        while (endA > start && endB > start && key(a.get(endA - 1)).equals(key(b.get(endB - 1)))) {
            endA--;
            endB--;
        }
        List<String> removed = new ArrayList<>();
        List<String> added = new ArrayList<>();
        align(a.subList(start, endA), b.subList(start, endB), removed, added);
        return pair(removed, added);
    }

    static List<String> sentences(String text) {
        List<String> out = new ArrayList<>();
        for (String s : SENTENCE_END.split(text)) {
            String trimmed = s.strip();
            if (!trimmed.isEmpty()) {
                out.add(trimmed);
            }
        }
        return out;
    }

    private static String key(String sentence) {
        return sentence.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static void align(List<String> a, List<String> b, List<String> removed, List<String> added) {
        if ((long) a.size() * b.size() > MAX_CELLS) {
            Set<String> inB = new HashSet<>(b.stream().map(SentenceDiff::key).toList());
            Set<String> inA = new HashSet<>(a.stream().map(SentenceDiff::key).toList());
            a.stream().filter(s -> !inB.contains(key(s))).forEach(removed::add);
            b.stream().filter(s -> !inA.contains(key(s))).forEach(added::add);
            return;
        }
        int n = a.size();
        int m = b.size();
        String[] ka = a.stream().map(SentenceDiff::key).toArray(String[]::new);
        String[] kb = b.stream().map(SentenceDiff::key).toArray(String[]::new);
        int[][] lcs = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                lcs[i][j] = ka[i].equals(kb[j])
                        ? lcs[i + 1][j + 1] + 1
                        : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        int i = 0;
        int j = 0;
        while (i < n && j < m) {
            if (ka[i].equals(kb[j])) {
                i++;
                j++;
            } else if (lcs[i + 1][j] >= lcs[i][j + 1]) {
                removed.add(a.get(i++));
            } else {
                added.add(b.get(j++));
            }
        }
        while (i < n) {
            removed.add(a.get(i++));
        }
        while (j < m) {
            added.add(b.get(j++));
        }
    }

    /** Pairs similar removed and added sentences as modifications; a rewrite too large to compare is left as is. */
    private static List<Change> pair(List<String> removed, List<String> added) {
        List<Change> changes = new ArrayList<>();
        boolean[] used = new boolean[added.size()];
        boolean compare = (long) removed.size() * added.size() <= MAX_CELLS;
        List<Set<String>> addedWords = compare ? added.stream().map(SentenceDiff::words).toList() : List.of();
        for (String before : removed) {
            int best = -1;
            double bestScore = PAIRING_SIMILARITY;
            Set<String> beforeWords = compare ? words(before) : Set.of();
            for (int k = 0; compare && k < added.size(); k++) {
                double score = used[k] ? -1 : jaccard(beforeWords, addedWords.get(k));
                if (score >= bestScore) {
                    best = k;
                    bestScore = score;
                }
            }
            if (best >= 0) {
                used[best] = true;
                changes.add(Change.modified(before, added.get(best)));
            } else {
                changes.add(Change.removed(before));
            }
        }
        for (int k = 0; k < added.size(); k++) {
            if (!used[k]) {
                changes.add(Change.added(added.get(k)));
            }
        }
        return changes;
    }

    static double similarity(String x, String y) {
        return jaccard(words(x), words(y));
    }

    private static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) {
            return 1;
        }
        int common = 0;
        for (String word : a) {
            if (b.contains(word)) {
                common++;
            }
        }
        return (double) common / (a.size() + b.size() - common);
    }

    static Set<String> words(String s) {
        Set<String> out = new LinkedHashSet<>();
        var m = WORD.matcher(s.toLowerCase(Locale.ROOT));
        while (m.find()) {
            out.add(m.group());
        }
        return out;
    }
}
