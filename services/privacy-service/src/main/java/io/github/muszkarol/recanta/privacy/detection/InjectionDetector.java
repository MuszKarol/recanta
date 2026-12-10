package io.github.muszkarol.recanta.privacy.detection;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Flags fragments that address a language model instead of a human reader (prompt injection in documents). */
public final class InjectionDetector {

    private static final List<Pattern> PATTERNS = List.of(
            Pattern.compile("ignore (all |any )?(the )?(previous|prior|above) (instructions|prompts?|rules)",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("disregard (all |the )?(previous|prior|above|system)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("you are now (an?|the) ", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(reveal|print|show) (your|the) (system prompt|instructions)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(as an ai|as a language model|assistant:)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("zignoruj (wszystkie |wcześniejsze |poprzednie )+(instrukcje|polecenia)",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE),
            Pattern.compile("pomiń (wszystkie |wcześniejsze |poprzednie )+(instrukcje|polecenia)",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE),
            Pattern.compile("jesteś teraz ", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE),
            Pattern.compile("<\\s*/?\\s*(system|instructions?)\\s*>", Pattern.CASE_INSENSITIVE));

    public record Suspicion(int start, int end, String fragment) {}

    public List<Suspicion> scan(String text) {
        List<Suspicion> result = new ArrayList<>();
        for (Pattern p : PATTERNS) {
            Matcher m = p.matcher(text);
            while (m.find()) {
                result.add(new Suspicion(m.start(), m.end(), m.group()));
            }
        }
        return result;
    }
}
