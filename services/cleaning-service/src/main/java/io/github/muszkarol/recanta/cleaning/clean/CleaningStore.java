package io.github.muszkarol.recanta.cleaning.clean;

import java.util.List;
import java.util.Optional;

public interface CleaningStore {

    record Candidate(String versionId, long simHash) {}

    Optional<CleanedVersion> find(String tenantId, String versionId);

    void save(CleanedVersion version);

    /** Earliest version of another document with exactly this text. */
    Optional<String> firstWithHash(String tenantId, String sha256, String excludeDocumentId);

    /** Versions of other documents that share at least one SimHash band with the fingerprint. */
    List<Candidate> sharingBand(String tenantId, long simHash, String excludeDocumentId, int limit);
}
