package io.github.muszkarol.recanta.privacy.detection;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Flags fragments that address a language model instead of a human reader (prompt injection in documents). */
public final class InjectionDetector {

    // Words may be split by any run of whitespace, so a line break cannot hide an instruction.
    private static final List<Pattern> PATTERNS = List.of(
            Pattern.compile("ignore\\s++(?:(?:all|any)\\s++)?(?:the\\s++)?(?:previous|prior|above)\\s++"
                    + "(?:instructions|prompts?|rules)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("disregard\\s++(?:(?:all|the)\\s++)?(?:previous|prior|above|system)",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("you\\s++are\\s++now\\s++(?:an?|the)\\s", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(?:reveal|print|show)\\s++(?:your|the)\\s++(?:system\\s++prompt|instructions)",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\b(?:as\\s++an\\s++ai|as\\s++a\\s++language\\s++model|assistant:)",
                    Pattern.CASE_INSENSITIVE),
            Pattern.compile("zignoruj\\s++(?:(?:wszystkie|wcześniejsze|poprzednie)\\s++)++(?:instrukcje|polecenia)",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE),
            Pattern.compile("pomiń\\s++(?:(?:wszystkie|wcześniejsze|poprzednie)\\s++)++(?:instrukcje|polecenia)",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE),
            Pattern.compile("jesteś\\s++teraz\\s", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE),
            Pattern.compile("<\\s*+/?\\s*+(?:system|instructions?)\\s*+>", Pattern.CASE_INSENSITIVE));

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
