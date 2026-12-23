package io.github.muszkarol.recanta.audit.log;

import io.github.muszkarol.recanta.commons.hash.HashChain;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Recomputes the chain, then checks it against the anchor manifests read back from the WORM bucket, not against
 * the database's copy of them. The anchors catch a chain that was rewritten and rehashed as a whole, which the
 * links alone cannot.
 */
public class AuditVerifier {

    public record Result(String tenantId, long checked, @Nullable Long firstBrokenSeq, int anchorsChecked,
            @Nullable Long firstMismatchedAnchorSeq, String lastHash) {

        public boolean intact() {
            return firstBrokenSeq == null && firstMismatchedAnchorSeq == null;
        }
    }

    private static final int PAGE = 1000;
    private static final int MAX_ANCHORS = 10_000;

    private final AuditStore store;
    private final ObjectStorage storage;
    private final JsonMapper json;

    public AuditVerifier(AuditStore store, ObjectStorage storage, JsonMapper json) {
        this.store = store;
        this.storage = storage;
        this.json = json;
    }

    public Result verify(String tenantId) {
        long after = 0;
        long checked = 0;
        String previous = HashChain.GENESIS;
        Long broken = null;
        while (broken == null) {
            List<ChainedEntry> page = store.slice(tenantId, after, PAGE);
            if (page.isEmpty()) {
                break;
            }
            for (ChainedEntry e : page) {
                String expected = HashChain.link(previous, e.entry().canonical());
                if (e.seq() != after + 1 || !e.prevHash().equals(previous) || !expected.equals(e.hash())) {
                    broken = e.seq();
                    break;
                }
                previous = e.hash();
                after = e.seq();
                checked++;
            }
        }
        List<Anchor> anchors = store.anchors(tenantId, MAX_ANCHORS);
        Long mismatched = null;
        for (Anchor anchor : anchors.reversed()) {
            if (!matches(tenantId, anchor)) {
                mismatched = anchor.lastSeq();
                break;
            }
        }
        return new Result(tenantId, checked, broken, anchors.size(), mismatched, previous);
    }

    private boolean matches(String tenantId, Anchor anchor) {
        JsonNode manifest;
        try {
            manifest = json.readTree(storage.get(anchor.manifestUri()));
        } catch (RuntimeException e) {
            return false;
        }
        long lastSeq = manifest.path("lastSeq").asLong(-1);
        String lastHash = manifest.path("lastHash").asString("");
        Optional<ChainedEntry> pinned = store.entry(tenantId, lastSeq);
        return manifest.path("tenantId").asString("").equals(tenantId) && pinned.isPresent()
                && pinned.get().hash().equals(lastHash);
    }
}
