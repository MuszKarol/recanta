package io.github.muszkarol.recanta.audit.log;

import io.github.muszkarol.recanta.commons.hash.HashChain;
import io.github.muszkarol.recanta.commons.schedule.ClusterLock;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.databind.json.JsonMapper;

/**
 * Copies every new part of each tenant's chain to a bucket with Object Lock: the entries as NDJSON and a manifest
 * with their last hash. A part that does not continue the last anchor is not copied, so a broken chain is never
 * pinned as if it were intact.
 */
public class AuditAnchoring {

    private static final Logger log = LoggerFactory.getLogger(AuditAnchoring.class);
    private static final int PAGE = 1000;

    private final AuditStore store;
    private final ObjectStorage storage;
    private final String bucket;
    private final int maxBatch;
    private final JsonMapper json;
    private final Clock clock;
    private final ClusterLock lock;

    public AuditAnchoring(AuditStore store, ObjectStorage storage, String bucket, int maxBatch, JsonMapper json,
            Clock clock, ClusterLock lock) {
        this.store = store;
        this.storage = storage;
        this.bucket = bucket;
        this.maxBatch = maxBatch;
        this.json = json;
        this.clock = clock;
        this.lock = lock;
    }

    @Scheduled(cron = "${recanta.audit.anchor-cron:0 15 0 * * *}", zone = "UTC")
    public void anchorAll() {
        lock.run("audit-anchoring", this::anchorTenants);
    }

    private void anchorTenants() {
        for (ChainHead head : store.heads()) {
            try {
                while (anchor(head.tenantId()).isPresent()) {
                    // keep going until the tenant's chain is fully anchored
                }
            } catch (RuntimeException e) {
                log.error("Anchoring the audit chain of tenant {} failed", head.tenantId(), e);
            }
        }
    }

    public Optional<Anchor> anchor(String tenantId) {
        Optional<Anchor> last = store.lastAnchor(tenantId);
        long after = last.map(Anchor::lastSeq).orElse(0L);
        String previous = last.map(Anchor::lastHash).orElse(HashChain.GENESIS);
        ByteArrayOutputStream batch = new ByteArrayOutputStream();
        long first = after + 1;
        long count = 0;
        while (count < maxBatch) {
            List<ChainedEntry> page = store.slice(tenantId, after, (int) Math.min(PAGE, maxBatch - count));
            if (page.isEmpty()) {
                break;
            }
            for (ChainedEntry e : page) {
                if (e.seq() != after + 1 || !e.prevHash().equals(previous)
                        || !HashChain.link(previous, e.entry().canonical()).equals(e.hash())) {
                    throw new IllegalStateException("Audit chain of tenant " + tenantId + " is broken at seq "
                            + e.seq() + "; not anchoring");
                }
                batch.writeBytes(json.writeValueAsBytes(line(e)));
                batch.write('\n');
                previous = e.hash();
                after = e.seq();
                count++;
            }
        }
        if (count == 0) {
            return Optional.empty();
        }
        byte[] content = batch.toByteArray();
        String prefix = tenantId + "/" + "%012d-%012d".formatted(first, after);
        storage.put(bucket, prefix + ".ndjson", content, "application/x-ndjson");
        Instant now = clock.instant();
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("tenantId", tenantId);
        manifest.put("firstSeq", first);
        manifest.put("lastSeq", after);
        manifest.put("lastHash", previous);
        manifest.put("batchSha256", HashChain.sha256Hex(content));
        manifest.put("anchoredAt", now.toString());
        URI manifestUri = storage.put(bucket, prefix + ".json", json.writeValueAsBytes(manifest),
                "application/json");
        Anchor anchor = new Anchor(tenantId, first, after, previous, HashChain.sha256Hex(content), manifestUri, now);
        store.saveAnchor(anchor);
        return Optional.of(anchor);
    }

    private static Map<String, Object> line(ChainedEntry e) {
        AuditEntry a = e.entry();
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("seq", e.seq());
        line.put("eventId", a.eventId());
        line.put("occurredAt", a.occurredAt().toString());
        line.put("service", a.service());
        line.put("actorType", a.actorType());
        line.put("actorId", a.actorId());
        line.put("action", a.action());
        line.put("resourceType", a.resourceType());
        line.put("resourceId", a.resourceId());
        line.put("decision", a.decision());
        line.put("traceId", a.traceId());
        line.put("attributes", a.attributes());
        line.put("prevHash", e.prevHash());
        line.put("hash", e.hash());
        return line;
    }
}
