package io.github.muszkarol.recanta.privacy.detection;

/** Maps decimal digits of any script, such as full-width or Arabic-Indic, to ASCII. */
public final class Digits {

    private Digits() {}

    public static String ascii(String value) {
        StringBuilder out = new StringBuilder(value.length());
        value.codePoints().forEach(c -> {
            int digit = Character.getType(c) == Character.DECIMAL_DIGIT_NUMBER ? Character.digit(c, 10) : -1;
            if (digit >= 0) {
                out.append((char) ('0' + digit));
            } else {
                out.appendCodePoint(c);
            }
        });
        return out.toString();
    }
}
