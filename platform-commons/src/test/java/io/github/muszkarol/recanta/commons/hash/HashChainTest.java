package io.github.muszkarol.recanta.commons.hash;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class HashChainTest {

    @Test
    void detectsTamperedRecord() {
        List<String> records = List.of("a", "b", "c");
        List<String> hashes = new ArrayList<>();
        String prev = HashChain.GENESIS;
        for (String r : records) {
            prev = HashChain.link(prev, r);
            hashes.add(prev);
        }

        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, records, hashes)).isEqualTo(-1);
        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, List.of("a", "x", "c"), hashes)).isEqualTo(1);
    }

    @Test
    void hashIsLowercaseHexOf64Chars() {
        assertThat(HashChain.sha256Hex("recanta")).hasSize(64).matches("[0-9a-f]+");
    }
}
