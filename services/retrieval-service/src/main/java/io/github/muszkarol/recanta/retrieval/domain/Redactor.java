package io.github.muszkarol.recanta.retrieval.domain;

import java.util.regex.Pattern;

public final class Redactor {

    private static final Pattern MARKER = Pattern.compile("\\[([A-Z_]+):tok_[0-9a-f]{20}]");

    private Redactor() {}

    public static String apply(String text, Anonymization level) {
        return level == Anonymization.MASKED ? MARKER.matcher(text).replaceAll("[$1]") : text;
    }
}
