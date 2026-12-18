package io.github.muszkarol.recanta.privacy.detection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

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
        // Kept findings never overlap each other, so only the neighbours by start can overlap a candidate.
        TreeMap<Integer, PiiFinding> kept = new TreeMap<>();
        for (PiiFinding f : all) {
            var before = kept.floorEntry(f.start());
            var after = kept.ceilingEntry(f.start());
            boolean free = (before == null || !before.getValue().overlaps(f))
                    && (after == null || !after.getValue().overlaps(f));
            if (free) {
                kept.put(f.start(), f);
            }
        }
        return List.copyOf(kept.values());
    }
}
