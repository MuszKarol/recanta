package io.github.muszkarol.recanta.privacy.detection;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

/** Named entities (people, places) from the Presidio Analyzer REST API; IDs stay with the Polish recognizers. */
public class PresidioRecognizer implements Recognizer {

    private static final Map<String, EntityType> MAPPING = Map.of(
            "PERSON", EntityType.PERSON,
            "LOCATION", EntityType.LOCATION);

    record Result(String entity_type, int start, int end, double score) {}

    private final RestClient http;
    private final double minScore;

    public PresidioRecognizer(RestClient http, double minScore) {
        this.http = http;
        this.minScore = minScore;
    }

    @Override
    public List<PiiFinding> analyze(String text, String language) {
        @Nullable List<Result> results = http.post().uri("/analyze")
                .body(Map.of("text", text, "language", language, "entities", Set.copyOf(MAPPING.keySet())))
                .retrieve()
                .body(new ParameterizedTypeReference<List<Result>>() {});
        if (results == null) {
            return List.of();
        }
        return results.stream()
                .filter(r -> r.score() >= minScore && MAPPING.containsKey(r.entity_type()))
                .map(r -> new PiiFinding(MAPPING.get(r.entity_type()), r.start(), r.end(), r.score(), "presidio"))
                .toList();
    }
}
