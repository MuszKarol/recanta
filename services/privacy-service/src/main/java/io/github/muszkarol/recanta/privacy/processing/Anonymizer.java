package io.github.muszkarol.recanta.privacy.processing;

import io.github.muszkarol.recanta.privacy.detection.PiiFinding;
import io.github.muszkarol.recanta.privacy.pseudonym.Normalizer;
import io.github.muszkarol.recanta.privacy.pseudonym.Pseudonymizer;
import java.util.ArrayList;
import java.util.List;

/** Replaces findings with {@code [TYPE:tok_...]} markers that downstream redaction can recognize. */
public class Anonymizer {

    public record Output(String text, List<AppliedFinding> applied, List<String> originals) {}

    private final Pseudonymizer pseudonymizer;

    public Anonymizer(Pseudonymizer pseudonymizer) {
        this.pseudonymizer = pseudonymizer;
    }

    public Output pseudonymize(String tenantId, String text, List<PiiFinding> findings) {
        StringBuilder out = new StringBuilder(text.length());
        List<AppliedFinding> applied = new ArrayList<>();
        List<String> originals = new ArrayList<>();
        int cursor = 0;
        for (PiiFinding f : findings) {
            String original = text.substring(f.start(), f.end());
            String normalized = Normalizer.normalize(f.type(), original);
            String token = pseudonymizer.token(tenantId, f.type().name() + ":" + normalized);
            out.append(text, cursor, f.start()).append('[').append(f.type().name()).append(':').append(token)
                    .append(']');
            cursor = f.end();
            applied.add(new AppliedFinding(f.type(), f.start(), f.end(), f.confidence(), "PSEUDONYMIZED", token));
            originals.add(normalized);
        }
        out.append(text, cursor, text.length());
        return new Output(out.toString(), applied, originals);
    }
}
