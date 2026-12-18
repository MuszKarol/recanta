package io.github.muszkarol.recanta.steward.classify;

import io.github.muszkarol.recanta.steward.diff.Change;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Hard rules: a change to a number, a date or a word of obligation is always material, whatever a model says.
 * Changes that only touch case, spacing or punctuation are cosmetic. Everything else is left to the model.
 */
public final class MaterialityRules {

    public record Result(Set<Reason> reasons, List<Change> undecided) {

        public boolean material() {
            return reasons.contains(Reason.NUMBERS) || reasons.contains(Reason.DATES)
                    || reasons.contains(Reason.OBLIGATION);
        }
    }

    private static final Pattern NUMBER = Pattern.compile("\\d++(?:[.,]\\d++)*+\\s*+%?");
    private static final Pattern WORD = Pattern.compile("[\\p{L}]+");
    private static final Set<String> MONTHS = Set.of(
            "stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca", "lipca", "sierpnia", "września",
            "października", "listopada", "grudnia", "styczeń", "luty", "marzec", "kwiecień", "maj", "czerwiec",
            "lipiec", "sierpień", "wrzesień", "październik", "listopad", "grudzień",
            "january", "february", "march", "april", "may", "june", "july", "august", "september", "october",
            "november", "december");
    private static final Set<String> OBLIGATION = Set.of(
            "musi", "muszą", "musisz", "należy", "trzeba", "wymagane", "wymagany", "wymagana", "wymaga",
            "obowiązkowo", "obowiązkowe", "obowiązek", "zakaz", "zakazane", "zabrania", "zabronione", "wolno",
            "może", "mogą", "można", "powinien", "powinna", "powinno", "powinni", "nie", "nigdy", "zawsze", "tylko",
            "wyłącznie", "must", "shall", "required", "requires", "mandatory", "prohibited", "forbidden", "may",
            "should", "not", "never", "always", "only", "cannot");

    private MaterialityRules() {}

    public static Result apply(List<Change> changes) {
        Set<Reason> reasons = EnumSet.noneOf(Reason.class);
        List<Change> undecided = new ArrayList<>();
        for (Change c : changes) {
            String before = c.before() == null ? "" : c.before();
            String after = c.after() == null ? "" : c.after();
            if (c.kind() == Change.Kind.MODIFIED && letters(before).equals(letters(after))) {
                reasons.add(Reason.COSMETIC);
                continue;
            }
            boolean decided = false;
            if (!counts(NUMBER, before, null).equals(counts(NUMBER, after, null))) {
                reasons.add(Reason.NUMBERS);
                decided = true;
            }
            if (!counts(WORD, before, MONTHS).equals(counts(WORD, after, MONTHS))) {
                reasons.add(Reason.DATES);
                decided = true;
            }
            if (!counts(WORD, before, OBLIGATION).equals(counts(WORD, after, OBLIGATION))) {
                reasons.add(Reason.OBLIGATION);
                decided = true;
            }
            if (!decided) {
                undecided.add(c);
            }
        }
        return new Result(reasons, undecided);
    }

    private static String letters(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static Map<String, Integer> counts(Pattern pattern, String text, @Nullable Set<String> vocabulary) {
        Map<String, Integer> out = new HashMap<>();
        Matcher m = pattern.matcher(text.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String token = m.group().replaceAll("\\s", "").replace(',', '.');
            if (vocabulary == null || vocabulary.contains(token)) {
                out.merge(token, 1, Integer::sum);
            }
        }
        return out;
    }
}
