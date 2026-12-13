package io.github.muszkarol.recanta.compliance.application;

import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.ExportFormat;
import io.github.muszkarol.recanta.compliance.domain.ExportRecord;
import io.github.muszkarol.recanta.compliance.domain.ReportStatus;
import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.compliance.domain.TimelineEntry;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public final class CompliancePorts {

    private CompliancePorts() {}

    public interface ReportStore {

        /** False when the recall already has a report. */
        boolean createIfAbsent(BreachReport report);

        void save(BreachReport report);

        Optional<BreachReport> find(String tenantId, String reportId);

        Optional<BreachReport> findByRecall(String tenantId, String recallId);

        List<BreachReport> list(String tenantId, @Nullable ReportStatus status, int limit);

        /** Pending reports due now, pushed {@code lease} ahead so other instances skip them meanwhile. */
        List<BreachReport> claimDue(Instant now, Duration lease, int limit);

        void saveVersion(ReportVersion version);

        Optional<ReportVersion> version(String reportId, int version);

        List<ReportVersion> versions(String reportId);
    }

    public interface ExportStore {

        void save(ExportRecord export);

        List<ExportRecord> exports(String tenantId, String reportId);

        Optional<ExportRecord> export(String tenantId, String reportId, String exportId);
    }

    public interface TimelineStore {

        /** Idempotent by event id. An ACK without a recall id is linked through its revocation. */
        void append(TimelineEntry entry);

        @Nullable String recallOfRevocation(String tenantId, String revocationId);

        List<TimelineEntry> timeline(String tenantId, String recallId);
    }

    /** recall-service, read with the service's own token. */
    public interface RecallSource {

        record RecallView(String recallId, RecallType type, Severity severity, String reason, String status,
                Instant openedAt, Instant awarenessAt, @Nullable String impactId) {}

        RecallView recall(String tenantId, String recallId);
    }

    /** lineage-service, read with the service's own token. */
    public interface ImpactSource {

        record Summary(long agents, long users, long external, long answers, long citedAnswers, long artifacts,
                long requests, long dataSubjects, List<String> dataCategories, boolean truncated) {}

        record ImpactView(String impactId, String hash, Instant computedAt, Summary summary) {}

        ImpactView impact(String tenantId, String impactId);

        /** Recomputes the snapshot hash in lineage-service; false means the stored report was altered. */
        boolean verify(String tenantId, String impactId);

        List<String> dataSubjects(String tenantId, String impactId);
    }

    public interface Renderer {

        /** DOCX or PDF of one report version. */
        byte[] render(BreachReport report, ReportVersion version, ExportFormat format);
    }

    /** WORM storage: objects cannot be overwritten or deleted during retention. */
    public interface Archive {

        String put(String key, byte[] content, String contentType);

        /** Empty when the object or the pinned version no longer exists. */
        Optional<byte[]> get(String uri);
    }
}
