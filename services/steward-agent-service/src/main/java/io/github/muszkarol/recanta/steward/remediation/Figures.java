package io.github.muszkarol.recanta.steward.remediation;

import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Numbers, amounts and percentages: a corrected answer that states other figures has changed, whatever the model says. */
final class Figures {

    private static final Pattern NUMBER = Pattern.compile("\\d++(?:[.,]\\d++)*+\\s?+%?");

    private Figures() {}

    static Set<String> of(String text) {
        Set<String> found = new TreeSet<>();
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            found.add(m.group().replace(" ", "").replace(',', '.'));
        }
        return found;
    }

    static boolean differ(String original, String corrected) {
        return !of(original).equals(of(corrected));
    }
}
