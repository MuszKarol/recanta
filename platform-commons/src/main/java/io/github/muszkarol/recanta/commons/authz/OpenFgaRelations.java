package io.github.muszkarol.recanta.commons.authz;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.web.client.RestClient;

/** OpenFGA HTTP API client. The current time is always sent as {@code now} for the active_grant condition. */
public class OpenFgaRelations implements Relations {

    private final RestClient http;
    private final String storeId;
    private final @Nullable String modelId;
    private final Clock clock;

    public OpenFgaRelations(RestClient http, String storeId, @Nullable String modelId, Clock clock) {
        this.http = http;
        this.storeId = storeId;
        this.modelId = modelId;
        this.clock = clock;
    }

    record CheckResponse(boolean allowed) {}

    record ListObjectsResponse(List<String> objects) {}

    @Override
    public boolean check(String user, String relation, String object) {
        Map<String, Object> body = base();
        body.put("tuple_key", Map.of("user", user, "relation", relation, "object", object));
        body.put("context", Map.of("now", clock.instant().toString()));
        CheckResponse response = http.post().uri("/stores/{store}/check", storeId).body(body)
                .retrieve().body(CheckResponse.class);
        return response != null && response.allowed();
    }

    @Override
    public Set<String> listObjects(String user, String relation, String type) {
        Map<String, Object> body = base();
        body.put("type", type);
        body.put("relation", relation);
        body.put("user", user);
        body.put("context", Map.of("now", clock.instant().toString()));
        ListObjectsResponse response = http.post().uri("/stores/{store}/list-objects", storeId).body(body)
                .retrieve().body(ListObjectsResponse.class);
        if (response == null || response.objects() == null) {
            return Set.of();
        }
        String prefix = type + ":";
        return response.objects().stream()
                .map(o -> o.startsWith(prefix) ? o.substring(prefix.length()) : o)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void write(Collection<RelationTuple> tuples) {
        if (!tuples.isEmpty()) {
            Map<String, Object> body = base();
            body.put("writes", Map.of("tuple_keys", toKeys(tuples, true), "on_duplicate", "ignore"));
            http.post().uri("/stores/{store}/write", storeId).body(body).retrieve().toBodilessEntity();
        }
    }

    @Override
    public void delete(Collection<RelationTuple> tuples) {
        if (!tuples.isEmpty()) {
            Map<String, Object> body = base();
            body.put("deletes", Map.of("tuple_keys", toKeys(tuples, false), "on_missing", "ignore"));
            http.post().uri("/stores/{store}/write", storeId).body(body).retrieve().toBodilessEntity();
        }
    }

    private Map<String, Object> base() {
        Map<String, Object> body = new LinkedHashMap<>();
        if (modelId != null) {
            body.put("authorization_model_id", modelId);
        }
        return body;
    }

    private static List<Map<String, Object>> toKeys(Collection<RelationTuple> tuples, boolean withCondition) {
        List<Map<String, Object>> keys = new ArrayList<>();
        for (RelationTuple t : tuples) {
            Map<String, Object> key = new LinkedHashMap<>();
            key.put("user", t.user());
            key.put("relation", t.relation());
            key.put("object", t.object());
            if (withCondition && t.expiresAt() != null) {
                key.put("condition", Map.of("name", "active_grant",
                        "context", Map.of("expires_at", t.expiresAt().toString())));
            }
            keys.add(key);
        }
        return keys;
    }
}
