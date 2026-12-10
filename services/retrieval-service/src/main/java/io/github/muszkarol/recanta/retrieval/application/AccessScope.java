package io.github.muszkarol.recanta.retrieval.application;

import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** What one request may read: per space the highest level, the grant that allows it and the redaction level. */
public record AccessScope(Map<String, SpaceGrant> spaces) {

    public record SpaceGrant(int maxLevel, String grantId, Anonymization anonymization, int maxChunks) {}

    public AccessScope {
        spaces = Map.copyOf(spaces);
    }

    public Map<String, Integer> levelBySpace() {
        return spaces.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().maxLevel()));
    }

    public boolean allows(String spaceId, int classification) {
        SpaceGrant grant = spaces.get(spaceId);
        return grant != null && classification <= grant.maxLevel();
    }

    public @Nullable SpaceGrant grant(String spaceId) {
        return spaces.get(spaceId);
    }

    public int maxChunks() {
        return spaces.values().stream().mapToInt(SpaceGrant::maxChunks).min().orElse(0);
    }

    /** Grants that allowed the returned chunks, comma separated in a stable order. */
    public String grantIds(List<String> spaceIds) {
        return spaceIds.stream().map(spaces::get).filter(g -> g != null).map(SpaceGrant::grantId)
                .collect(Collectors.toCollection(TreeSet::new)).stream().collect(Collectors.joining(","));
    }
}
