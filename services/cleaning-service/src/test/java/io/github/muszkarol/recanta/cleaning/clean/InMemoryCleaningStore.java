package io.github.muszkarol.recanta.cleaning.clean;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

class InMemoryCleaningStore implements CleaningStore {

    final Map<String, CleanedVersion> versions = new LinkedHashMap<>();

    @Override
    public Optional<CleanedVersion> find(String tenantId, String versionId) {
        return Optional.ofNullable(versions.get(tenantId + "/" + versionId));
    }

    @Override
    public void save(CleanedVersion v) {
        versions.putIfAbsent(v.tenantId() + "/" + v.versionId(), v);
    }

    @Override
    public Optional<String> firstWithHash(String tenantId, String sha256, String excludeDocumentId) {
        return versions.values().stream()
                .filter(v -> v.tenantId().equals(tenantId) && v.sha256().equals(sha256)
                        && !v.documentId().equals(excludeDocumentId))
                .min(Comparator.comparing(CleanedVersion::cleanedAt))
                .map(CleanedVersion::versionId);
    }

    @Override
    public List<Candidate> sharingBand(String tenantId, long simHash, String excludeDocumentId, int limit) {
        return versions.values().stream()
                .filter(v -> v.tenantId().equals(tenantId) && v.simHash() != null
                        && !v.documentId().equals(excludeDocumentId))
                .filter(v -> IntStream.range(0, SimHash.BANDS)
                        .anyMatch(i -> SimHash.band(v.simHash(), i) == SimHash.band(simHash, i)))
                .limit(limit)
                .map(v -> new Candidate(v.versionId(), v.simHash()))
                .toList();
    }
}
