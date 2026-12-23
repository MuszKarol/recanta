package io.github.muszkarol.recanta.privacy.pseudonym;

import io.github.muszkarol.recanta.privacy.detection.Digits;
import io.github.muszkarol.recanta.privacy.detection.EntityType;
import java.util.Locale;

/** Canonical form of a value so that formatting differences yield the same pseudonym. */
public final class Normalizer {

    private Normalizer() {}

    public static String normalize(EntityType type, String value) {
        String raw = Digits.ascii(value);
        return switch (type) {
            case PESEL, NIP, REGON -> raw.replaceAll("\\D", "");
            case IBAN, ID_CARD -> raw.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
            case PHONE -> {
                String digits = raw.replaceAll("\\D", "");
                yield digits.length() == 11 && digits.startsWith("48") ? digits.substring(2) : digits;
            }
            case EMAIL -> raw.strip().toLowerCase(Locale.ROOT);
            case PERSON, LOCATION -> raw.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        };
    }
}
