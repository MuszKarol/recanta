package io.github.muszkarol.recanta.cleaning.clean;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Makes extracted text stable for hashing, chunking and PII detection: one Unicode form, no invisible characters,
 * words split by line-end hyphens joined again and running page headers and footers removed. Tab-separated table
 * rows are kept as they are.
 */
public final class TextNormalizer {

    public record Normalized(String text, int boilerplateLines) {}

    private static final Pattern INVISIBLE = Pattern.compile("[\\uFEFF\\u200B-\\u200D\\u2060\\u00AD]");
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cc}&&[^\\n\\t]]");
    private static final Pattern LINE_END_HYPHEN = Pattern.compile("(\\p{Ll})-\\n(\\p{Ll})");
    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final int MAX_BOILERPLATE_LENGTH = 80;
    private static final Map<String, String> LIGATURES = Map.of(
            "\uFB00", "ff", "\uFB01", "fi", "\uFB02", "fl", "\uFB03", "ffi", "\uFB04", "ffl", "\uFB05", "st",
            "\uFB06", "st");

    private TextNormalizer() {}

    /** @param pages page count from extraction; running headers are only looked for in documents of 3+ pages */
    public static Normalized normalize(String text, @Nullable Integer pages) {
        String s = text.replace("\r\n", "\n").replace('\r', '\n').replace('\f', '\n');
        s = INVISIBLE.matcher(s).replaceAll("");
        s = Normalizer.normalize(s, Normalizer.Form.NFC);
        for (var ligature : LIGATURES.entrySet()) {
            s = s.replace(ligature.getKey(), ligature.getValue());
        }
        s = CONTROL.matcher(s).replaceAll(" ");
        s = s.replace('\u00A0', ' ').replaceAll("[ \\x0B]+", " ");
        s = s.replaceAll(" *\t *", "\t").replaceAll(" *\n *", "\n");
        s = LINE_END_HYPHEN.matcher(s).replaceAll("$1$2");
        int removed = 0;
        if (pages != null && pages >= 3) {
            String[] lines = s.split("\n", -1);
            int threshold = Math.max(3, (pages + 1) / 2);
            Map<String, Long> counts = new HashMap<>();
            for (String line : lines) {
                String key = boilerplateKey(line);
                if (key != null) {
                    counts.merge(key, 1L, Long::sum);
                }
            }
            StringBuilder kept = new StringBuilder(s.length());
            for (String line : lines) {
                String key = boilerplateKey(line);
                if (key != null && counts.get(key) >= threshold) {
                    removed++;
                    continue;
                }
                kept.append(line).append('\n');
            }
            s = kept.toString();
        }
        s = s.replaceAll("(?<!\t)\t++\n", "\n").replaceAll("\n{3,}", "\n\n").strip();
        return new Normalized(s, removed);
    }

    private static @Nullable String boilerplateKey(String line) {
        String trimmed = line.strip();
        if (trimmed.isEmpty() || trimmed.length() > MAX_BOILERPLATE_LENGTH || trimmed.indexOf('\t') >= 0) {
            return null;
        }
        return DIGITS.matcher(trimmed.toLowerCase(Locale.ROOT)).replaceAll("#");
    }
}
