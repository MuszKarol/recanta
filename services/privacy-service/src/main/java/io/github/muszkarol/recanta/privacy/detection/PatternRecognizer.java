package io.github.muszkarol.recanta.privacy.detection;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Regex candidate plus an optional validator applied to the normalized match. */
public final class PatternRecognizer implements Recognizer {

    private final EntityType type;
    private final Pattern pattern;
    private final Predicate<String> validator;
    private final double confidence;

    public PatternRecognizer(EntityType type, String regex, Predicate<String> validator, double confidence) {
        this.type = type;
        this.pattern = Pattern.compile(regex, Pattern.UNICODE_CHARACTER_CLASS);
        this.validator = validator;
        this.confidence = confidence;
    }

    @Override
    public List<PiiFinding> analyze(String text, String language) {
        List<PiiFinding> findings = new ArrayList<>();
        Matcher m = pattern.matcher(text);
        while (m.find()) {
            String normalized = Digits.ascii(m.group()).replaceAll("[\\s-]", "");
            if (validator.test(normalized)) {
                findings.add(new PiiFinding(type, m.start(), m.end(), confidence, "pattern:" + type));
            }
        }
        return findings;
    }

    public static List<Recognizer> polishDefaults() {
        return List.of(
                new PatternRecognizer(EntityType.PESEL, "(?<!\\d)\\d{11}(?!\\d)", PolishChecksums::pesel, 0.95),
                new PatternRecognizer(EntityType.NIP, "(?<!\\d)\\d{3}-?\\d{3}-?\\d{2}-?\\d{2}(?!\\d)",
                        PolishChecksums::nip, 0.9),
                new PatternRecognizer(EntityType.REGON, "(?<!\\d)(\\d{14}|\\d{9})(?!\\d)", PolishChecksums::regon, 0.85),
                new PatternRecognizer(EntityType.IBAN,
                        "(?<![A-Z0-9])(?:PL)?\\d{2}(?: ?\\d{4}){6}(?![0-9])|(?<![A-Z0-9])[A-Z]{2}\\d{2}(?: ?[A-Z0-9]{4}){2,7}(?: ?[A-Z0-9]{1,4})?(?![A-Z0-9])",
                        v -> PolishChecksums.iban(v.length() == 26 && v.chars().allMatch(Character::isDigit) ? "PL" + v : v),
                        0.95),
                new PatternRecognizer(EntityType.ID_CARD, "(?<![A-Za-z0-9])[A-Z]{3} ?\\d{6}(?!\\d)",
                        PolishChecksums::idCard, 0.9),
                new PatternRecognizer(EntityType.EMAIL,
                        "(?<![A-Za-z0-9._%+-])[A-Za-z0-9._%+-]++@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", v -> true, 0.99),
                new PatternRecognizer(EntityType.PHONE,
                        "(?<![\\d+])(?:\\+48[ -]?)?(?:\\d{3}[ -]?\\d{3}[ -]?\\d{3})(?!\\d)",
                        v -> v.replace("+48", "").length() == 9, 0.6));
    }
}
