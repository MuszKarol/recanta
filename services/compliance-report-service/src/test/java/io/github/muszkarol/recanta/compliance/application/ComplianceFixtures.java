package io.github.muszkarol.recanta.compliance.application;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.compliance.domain.BreachReport;
import io.github.muszkarol.recanta.compliance.domain.ExportFormat;
import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

/** Wires the application services with in-memory stores and fake neighbours. */
class ComplianceFixtures {

    static final Instant AWARE = Instant.parse("2026-12-01T08:00:00Z");
    static final Instant OPENED = AWARE.plusSeconds(1800);

    static class MutableClock extends Clock {

        Instant now = OPENED;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }
    }

    static class FakeRecalls implements CompliancePorts.RecallSource {

        final Map<String, RecallView> recalls = new HashMap<>();
        RuntimeException failure;

        @Override
        public RecallView recall(String tenantId, String recallId) {
            if (failure != null) {
                throw failure;
            }
            return recalls.get(recallId);
        }
    }

    static class FakeImpacts implements CompliancePorts.ImpactSource {

        final Map<String, ImpactView> impacts = new HashMap<>();
        final Map<String, List<String>> subjects = new HashMap<>();
        boolean valid = true;

        @Override
        public ImpactView impact(String tenantId, String impactId) {
            return impacts.get(impactId);
        }

        @Override
        public boolean verify(String tenantId, String impactId) {
            return valid;
        }

        @Override
        public List<String> dataSubjects(String tenantId, String impactId) {
            return subjects.getOrDefault(impactId, List.of());
        }
    }

    static class FakeArchive implements CompliancePorts.Archive {

        final Map<String, byte[]> objects = new HashMap<>();

        @Override
        public String put(String key, byte[] content, String contentType) {
            String uri = "s3://recanta-breach-reports/" + key;
            if (objects.putIfAbsent(uri, content) != null) {
                throw new IllegalStateException("WORM: " + uri + " exists");
            }
            return uri;
        }

        @Override
        public Optional<byte[]> get(String uri) {
            return Optional.ofNullable(objects.get(uri));
        }
    }

    static class FakeRenderer implements CompliancePorts.Renderer {

        @Override
        public byte[] render(BreachReport report, ReportVersion version, ExportFormat format) {
            return (format + " " + report.reportId() + " v" + version.version())
                    .getBytes(StandardCharsets.UTF_8);
        }
    }

    final InMemoryComplianceStore store = new InMemoryComplianceStore();
    final FakeRecalls recalls = new FakeRecalls();
    final FakeImpacts impacts = new FakeImpacts();
    final FakeArchive archive = new FakeArchive();
    final List<EventEnvelope<?>> published = new ArrayList<>();
    final List<AuditEvent> audit = new ArrayList<>();
    final MutableClock clock = new MutableClock();
    final JsonMapper json = JsonMapper.builder().build();
    final FactsBuilder facts = new FactsBuilder(recalls, impacts, store, tenant -> "dpo@" + tenant + ".test");
    final Drafter drafter = new Drafter(store, facts, new VersionHasher(json),
            new RetryPolicy(Duration.ofSeconds(30), Duration.ofMinutes(10), Integer.MAX_VALUE),
            (topic, event) -> published.add(event), audit::add, TransactionOperations.withoutTransaction(), clock,
            Duration.ofMinutes(2), 10);
    final BreachReports reports = new BreachReports(store, store, store, impacts, new FakeRenderer(), archive, facts,
            drafter, new EvidencePackage(json), (topic, event) -> published.add(event), clock);
    final TimelineRecorder recorder = new TimelineRecorder(store, store);

    static CallerContext caller(String subject, String... scopes) {
        return new CallerContext("acme", subject, null, "console", null, null, null, Set.of(scopes));
    }

    static CallerContext dpo() {
        return caller("dana", BreachReports.DPO_SCOPE);
    }

    void leakRecall(String recallId, String impactId) {
        recalls.recalls.put(recallId, new CompliancePorts.RecallSource.RecallView(recallId, RecallType.LEAK,
                Severity.CRITICAL, "PESEL numbers in the HR FAQ", "CONTAINED", OPENED, AWARE, impactId));
    }

    void impact(String impactId, long subjects, List<String> categories) {
        impacts.impacts.put(impactId, new CompliancePorts.ImpactSource.ImpactView(impactId, "h".repeat(64), OPENED,
                new CompliancePorts.ImpactSource.Summary(2, 5, 1, 4, 3, 0, 12, subjects, categories, false)));
    }

    /** A LEAK recall with personal data, its pending report and a first draft. */
    BreachReport drafted() {
        leakRecall("rcl_1", "imp_1");
        impact("imp_1", 2, List.of("PESEL"));
        impacts.subjects.put("imp_1", List.of("tok_a", "tok_b"));
        store.createIfAbsent(BreachReport.pending("brp_1", "acme", "rcl_1", OPENED));
        drafter.draftDue();
        return store.reports.get("brp_1");
    }
}
