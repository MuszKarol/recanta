package io.github.muszkarol.recanta.privacy.processing;

import io.github.muszkarol.recanta.privacy.detection.InjectionDetector.Suspicion;
import java.net.URI;
import java.time.Instant;
import java.util.List;

public record ProcessingResult(
        String tenantId,
        String documentId,
        String versionId,
        URI anonymizedUri,
        List<AppliedFinding> findings,
        List<Suspicion> suspicions,
        int dataSubjects,
        Instant processedAt) {

    public ProcessingResult {
        findings = List.copyOf(findings);
        suspicions = List.copyOf(suspicions);
    }
}
