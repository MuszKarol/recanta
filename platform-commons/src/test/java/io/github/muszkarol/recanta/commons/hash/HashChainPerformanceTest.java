package io.github.muszkarol.recanta.commons.hash;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.testing.Performance;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("extended")
class HashChainPerformanceTest {

    private record Chain(List<String> records, List<String> hashes) {}

    private static Chain chain(int length) {
        List<String> records = new ArrayList<>(length);
        List<String> hashes = new ArrayList<>(length);
        String previous = HashChain.GENESIS;
        for (int i = 0; i < length; i++) {
            String record = "{\"seq\":" + i + ",\"action\":\"knowledge.search\",\"actor\":\"support-bot\"}";
            previous = HashChain.link(previous, record);
            records.add(record);
            hashes.add(previous);
        }
        return new Chain(records, hashes);
    }

    @Test
    void verifiesTwoHundredThousandAuditEntriesQuickly() {
        Chain chain = chain(200_000);
        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, chain.records(), chain.hashes())).isEqualTo(-1);

        Performance.assertWithin(Duration.ofSeconds(5),
                () -> HashChain.firstBrokenLink(HashChain.GENESIS, chain.records(), chain.hashes()));
    }

    @Test
    void verificationScalesLinearly() {
        Performance.assertScalesLinearly(size -> {
            Chain chain = chain(size);
            return () -> HashChain.firstBrokenLink(HashChain.GENESIS, chain.records(), chain.hashes());
        }, 20_000, 8);
    }
}
