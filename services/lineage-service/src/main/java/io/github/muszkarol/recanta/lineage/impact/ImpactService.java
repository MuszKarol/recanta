package io.github.muszkarol.recanta.lineage.impact;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.lineage.LineageException;
import io.github.muszkarol.recanta.lineage.LineageException.Code;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Dry runs of a recall. Computing reach reads the whole trace of a tenant, so it needs a dedicated scope that
 * only recall-service, stewards and the DPO get; reading a stored report needs a read scope. The pseudonyms of the
 * data subjects in a report need their own scope, given only to compliance-report-service for Art. 34 lists.
 */
public class ImpactService {

    public static final String COMPUTE_SCOPE = "impact:compute";
    public static final String READ_SCOPE = "impact:read";
    public static final String SUBJECTS_SCOPE = "impact:subjects";

    private final ImpactCalculator calculator;
    private final ImpactStore store;
    private final ReportHasher hasher;
    private final AuditClient audit;
    private final Clock clock;
    private final int defaultDepth;
    private final int maxDepth;
    private final int maxPageSize;

    public ImpactService(ImpactCalculator calculator, ImpactStore store, ReportHasher hasher, AuditClient audit,
            Clock clock, int defaultDepth, int maxDepth, int maxPageSize) {
        this.calculator = calculator;
        this.store = store;
        this.hasher = hasher;
        this.audit = audit;
        this.clock = clock;
        this.defaultDepth = defaultDepth;
        this.maxDepth = maxDepth;
        this.maxPageSize = maxPageSize;
    }

    public ImpactReport compute(CallerContext caller, ImpactScope scope) {
        require(caller, COMPUTE_SCOPE);
        if (scope.targetsNothing()) {
            throw new LineageException(Code.INVALID, "Scope needs at least one version, document or space");
        }
        if (scope.from() != null && scope.to() != null && scope.from().isAfter(scope.to())) {
            throw new LineageException(Code.INVALID, "Scope window ends before it starts");
        }
        int depth = scope.maxDepth() == null ? defaultDepth : scope.maxDepth();
        if (depth < 0 || depth > maxDepth) {
            throw new LineageException(Code.INVALID, "maxDepth must be between 0 and " + maxDepth);
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MILLIS);
        ImpactCalculator.Result result = calculator.compute(caller.tenantId(), scope, now, depth);
        var unsigned = new ImpactReport(Ids.newId("imp", now), caller.tenantId(), scope, result.targets(),
                result.summary(), result.exposures(), now, caller.subjectId(), "");
        ImpactReport report = new ImpactReport(unsigned.impactId(), unsigned.tenantId(), scope, unsigned.targets(),
                unsigned.summary(), unsigned.exposures(), now, unsigned.computedBy(), hasher.hash(unsigned));
        store.save(report);
        audit.record(new AuditEvent(now, caller.tenantId(), caller.isDelegated() ? "AGENT" : "USER",
                caller.subjectId(), "impact.computed", "impact", report.impactId(), null, null,
                Map.of("hash", report.hash(), "recallId", scope.recallId() == null ? "" : scope.recallId(),
                        "parties", Integer.toString(report.exposures().size()))));
        return report;
    }

    public ImpactReport get(CallerContext caller, String impactId) {
        requireRead(caller);
        return store.find(caller.tenantId(), impactId, false)
                .orElseThrow(() -> new LineageException(Code.NOT_FOUND, "Impact " + impactId + " not found"));
    }

    public ImpactStore.ExposurePage exposures(CallerContext caller, String impactId, @Nullable ExposureLevel minLevel,
            @Nullable PartyType type, int page, int size) {
        requireRead(caller);
        if (page < 0 || size < 1 || size > maxPageSize) {
            throw new LineageException(Code.INVALID, "page must be 0 or more and size between 1 and " + maxPageSize);
        }
        get(caller, impactId);
        return store.exposures(caller.tenantId(), impactId, minLevel, type, page, size);
    }

    public List<String> dataSubjects(CallerContext caller, String impactId) {
        require(caller, SUBJECTS_SCOPE);
        ImpactReport report = store.find(caller.tenantId(), impactId, false)
                .orElseThrow(() -> new LineageException(Code.NOT_FOUND, "Impact " + impactId + " not found"));
        List<String> tokens = calculator.dataSubjects(caller.tenantId(), report.targets());
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), caller.isDelegated() ? "AGENT" : "USER",
                caller.subjectId(), "impact.data_subjects_read", "impact", impactId, null, null,
                Map.of("subjects", Integer.toString(tokens.size()))));
        return tokens;
    }

    /** Recomputes the hash of the stored snapshot; false means the stored report was altered. */
    public boolean verify(CallerContext caller, String impactId) {
        requireRead(caller);
        ImpactReport report = store.find(caller.tenantId(), impactId, true)
                .orElseThrow(() -> new LineageException(Code.NOT_FOUND, "Impact " + impactId + " not found"));
        return hasher.verify(report);
    }

    private static void requireRead(CallerContext caller) {
        if (!caller.hasScope(READ_SCOPE) && !caller.hasScope(COMPUTE_SCOPE)) {
            throw new LineageException(Code.FORBIDDEN, "Token lacks scope " + READ_SCOPE);
        }
    }

    private static void require(CallerContext caller, String scope) {
        if (!caller.hasScope(scope)) {
            throw new LineageException(Code.FORBIDDEN, "Token lacks scope " + scope);
        }
    }
}
