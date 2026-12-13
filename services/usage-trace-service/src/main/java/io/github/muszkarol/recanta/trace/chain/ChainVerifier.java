package io.github.muszkarol.recanta.trace.chain;

import io.github.muszkarol.recanta.commons.hash.HashChain;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Recomputes the chain page by page; rows removed by retention are skipped by starting at the oldest row left. */
public class ChainVerifier {

    public record Result(String tenantId, long checked, @Nullable Long firstBrokenSeq, String lastHash) {

        public boolean intact() {
            return firstBrokenSeq == null;
        }
    }

    private static final int PAGE = 1000;

    private final TraceStore store;

    public ChainVerifier(TraceStore store) {
        this.store = store;
    }

    public Result verify(String tenantId) {
        long after = 0;
        long checked = 0;
        String previous = null;
        while (true) {
            List<ChainedRecord> page = store.chainSlice(tenantId, after, PAGE);
            if (page.isEmpty()) {
                return new Result(tenantId, checked, null, previous == null ? HashChain.GENESIS : previous);
            }
            for (ChainedRecord r : page) {
                if (previous == null) {
                    previous = r.prevHash();
                }
                String expected = HashChain.link(previous, r.record().canonical());
                if (!r.prevHash().equals(previous) || !expected.equals(r.hash())) {
                    return new Result(tenantId, checked, r.seq(), previous);
                }
                previous = r.hash();
                checked++;
                after = r.seq();
            }
        }
    }
}
