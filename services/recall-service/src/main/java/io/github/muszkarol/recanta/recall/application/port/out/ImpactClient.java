package io.github.muszkarol.recanta.recall.application.port.out;

import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** lineage-service {@code ComputeImpact} and its stored reports. */
public interface ImpactClient {

    /** {@code depth} above 0 marks a version derived from answers that cited the recalled knowledge. */
    record Target(String spaceId, String documentId, String versionId, List<String> chunkIds,
            @Nullable Integer depth, @Nullable List<String> viaAnswerIds) {

        public Target {
            chunkIds = List.copyOf(chunkIds);
            depth = depth == null ? 0 : depth;
            viaAnswerIds = viaAnswerIds == null ? List.of() : List.copyOf(viaAnswerIds);
        }

        public boolean derived() {
            return depth > 0;
        }
    }

    record Summary(long agents, long users, long external, long answers, long citedAnswers, long artifacts,
            long requests, long dataSubjects, List<String> dataCategories, Map<String, Long> exposureCounts,
            int depthReached, boolean truncated) {}

    record Impact(String impactId, String hash, List<Target> targets, Summary summary, Instant computedAt) {}

    record Exposure(String type, String partyId, ExposureLevel level, List<String> answerIds, List<String> agentIds,
            int requests, Instant firstAt, Instant lastAt) {}

    record ExposurePage(List<Exposure> items, int page, int size, long total) {}

    Impact compute(String tenantId, String recallId, RecallScope scope);

    Impact get(String tenantId, String impactId);

    ExposurePage exposures(String tenantId, String impactId, @Nullable ExposureLevel minLevel, @Nullable String type,
            int page, int size);
}
