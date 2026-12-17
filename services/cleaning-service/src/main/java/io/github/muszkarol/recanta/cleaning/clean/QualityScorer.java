package io.github.muszkarol.recanta.cleaning.clean;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Heuristic 0 to 100 score; each issue found takes points off. */
public final class QualityScorer {

    public record Quality(int score, Set<QualityIssue> issues) {}

    private static final int SHORT = 200;
    private static final int VERY_SHORT = 50;
    private static final double MIN_LETTER_RATIO = 0.6;
    private static final double MAX_ENCODING_ERRORS = 0.005;
    private static final double MAX_NOISY_TOKENS = 0.15;
    private static final double MIN_UNIQUE_LINES = 0.5;
    private static final int MIN_LINES_FOR_REPETITION = 10;
    /** UTF-8 Polish and common Latin letters decoded as Windows-1250/1252. */
    private static final Pattern MOJIBAKE = Pattern.compile("Ã[\\u0080-\\u00BF]|Ä[\\u0080-\\u00BF\\u2018-\\u2122]|Å[\\u0080-\\u00BF\\u201A-\\u203A]");

    private QualityScorer() {}

    public static Quality score(String text, boolean ocr) {
        Set<QualityIssue> issues = EnumSet.noneOf(QualityIssue.class);
        int score = 100;
        int length = text.length();
        if (length < SHORT) {
            issues.add(QualityIssue.TOO_SHORT);
            score -= length < VERY_SHORT ? 60 : 40;
        }
        long letters = text.codePoints().filter(Character::isLetter).count();
        long visible = text.codePoints().filter(c -> !Character.isWhitespace(c)).count();
        double letterRatio = visible == 0 ? 0 : (double) letters / visible;
        if (letterRatio < MIN_LETTER_RATIO) {
            issues.add(QualityIssue.LOW_LETTER_RATIO);
            score -= (int) Math.min(40, Math.round((MIN_LETTER_RATIO - letterRatio) * 100));
        }
        long broken = text.chars().filter(c -> c == '�').count() + MOJIBAKE.matcher(text).results().count();
        if (visible > 0 && (double) broken / visible > MAX_ENCODING_ERRORS) {
            issues.add(QualityIssue.ENCODING_ERRORS);
            score -= 30;
        }
        List<String> tokens = List.of(text.split("\\s+"));
        long noisy = tokens.stream().map(QualityScorer::stripEdgePunctuation)
                .filter(t -> t.length() > 1 && noisy(t))
                .count();
        if (!tokens.isEmpty() && (double) noisy / tokens.size() > MAX_NOISY_TOKENS) {
            issues.add(QualityIssue.NOISY_TEXT);
            score -= 25;
        }
        List<String> lines = text.lines().map(String::strip).filter(l -> !l.isEmpty()).toList();
        if (lines.size() >= MIN_LINES_FOR_REPETITION
                && (double) new HashSet<>(lines).size() / lines.size() < MIN_UNIQUE_LINES) {
            issues.add(QualityIssue.REPETITIVE);
            score -= 15;
        }
        if (ocr) {
            issues.add(QualityIssue.OCR);
            score -= 5;
        }
        return new Quality(Math.max(0, score), issues);
    }

    private static String stripEdgePunctuation(String token) {
        int start = 0;
        int end = token.length();
        while (start < end && punctuationOrSymbol(token.codePointAt(start))) {
            start += Character.charCount(token.codePointAt(start));
        }
        while (end > start && punctuationOrSymbol(token.codePointBefore(end))) {
            end -= Character.charCount(token.codePointBefore(end));
        }
        return token.substring(start, end);
    }

    /** A letter together with a character that is neither a letter, a number nor one of - ' . */
    private static boolean noisy(String token) {
        boolean letter = false;
        boolean other = false;
        for (int i = 0; i < token.length(); i += Character.charCount(token.codePointAt(i))) {
            int c = token.codePointAt(i);
            if (Character.isLetter(c)) {
                letter = true;
            } else if (!number(c) && c != '-' && c != '\'' && c != '.') {
                other = true;
            }
        }
        return letter && other;
    }

    private static boolean number(int c) {
        int type = Character.getType(c);
        return type == Character.DECIMAL_DIGIT_NUMBER || type == Character.LETTER_NUMBER
                || type == Character.OTHER_NUMBER;
    }

    private static boolean punctuationOrSymbol(int c) {
        return switch (Character.getType(c)) {
            case Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
                    Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
                    Character.OTHER_PUNCTUATION, Character.MATH_SYMBOL, Character.CURRENCY_SYMBOL,
                    Character.MODIFIER_SYMBOL, Character.OTHER_SYMBOL -> true;
            default -> false;
        };
    }
}
