package io.github.muszkarol.recanta.privacy.detection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Runs all recognizers and resolves overlaps: higher confidence wins, then the longer span. */
public class PiiAnalyzer {

    private final List<Recognizer> recognizers;

    public PiiAnalyzer(List<Recognizer> recognizers) {
        this.recognizers = List.copyOf(recognizers);
    }

    public List<PiiFinding> analyze(String text, String language) {
        List<PiiFinding> all = new ArrayList<>();
        for (Recognizer r : recognizers) {
            all.addAll(r.analyze(text, language));
        }
        all.sort(Comparator.comparingDouble(PiiFinding::confidence).reversed()
                .thenComparing(Comparator.comparingInt(PiiFinding::length).reversed())
                .thenComparingInt(PiiFinding::start));
        List<PiiFinding> kept = new ArrayList<>();
        for (PiiFinding f : all) {
            if (kept.stream().noneMatch(f::overlaps)) {
                kept.add(f);
            }
        }
        kept.sort(Comparator.comparingInt(PiiFinding::start));
        return kept;
    }
}
