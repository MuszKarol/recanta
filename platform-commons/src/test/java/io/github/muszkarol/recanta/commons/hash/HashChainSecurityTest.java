package io.github.muszkarol.recanta.commons.hash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

@Tag("extended")
@Tag("security")
class HashChainSecurityTest {

    private static final int LENGTH = 25;

    private final List<String> records = IntStream.range(0, LENGTH)
            .mapToObj(i -> "{\"seq\":" + i + ",\"action\":\"grant.created\",\"actor\":\"user-" + i + "\"}")
            .toList();
    private final List<String> hashes = chain(HashChain.GENESIS, records);

    static IntStream positions() {
        return IntStream.range(0, LENGTH);
    }

    @Test
    void acceptsTheUntouchedChain() {
        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, records, hashes)).isEqualTo(-1);
        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, List.of(), List.of())).isEqualTo(-1);
    }

    @ParameterizedTest
    @MethodSource("positions")
    void findsAnEditedRecordAtItsPosition(int position) {
        List<String> edited = new ArrayList<>(records);
        edited.set(position, edited.get(position).replace("grant.created", "grant.revoked"));

        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, edited, hashes)).isEqualTo(position);
    }

    @ParameterizedTest
    @MethodSource("positions")
    void findsAnEditedHashAtItsPosition(int position) {
        List<String> edited = new ArrayList<>(hashes);
        edited.set(position, HashChain.sha256Hex("forged"));

        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, records, edited)).isEqualTo(position);
    }

    @ParameterizedTest
    @MethodSource("positions")
    void findsAWhitespaceOnlyEdit(int position) {
        List<String> edited = new ArrayList<>(records);
        edited.set(position, edited.get(position) + " ");

        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, edited, hashes)).isEqualTo(position);
    }

    @ParameterizedTest
    @MethodSource("positions")
    void findsADeletedEntry(int position) {
        List<String> r = new ArrayList<>(records);
        List<String> h = new ArrayList<>(hashes);
        r.remove(position);
        h.remove(position);

        int expected = position == LENGTH - 1 ? -1 : position;
        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, r, h)).isEqualTo(expected);
    }

    @Test
    void aTruncatedChainOnlyShowsAgainstTheKnownHead() {
        List<String> r = records.subList(0, LENGTH - 3);
        List<String> h = hashes.subList(0, LENGTH - 3);

        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, r, h)).isEqualTo(-1);
        assertThat(h.getLast()).isNotEqualTo(hashes.getLast());
    }

    @ParameterizedTest
    @MethodSource("positions")
    void findsAnInsertedEntry(int position) {
        List<String> r = new ArrayList<>(records);
        List<String> h = new ArrayList<>(hashes);
        r.add(position, "{\"seq\":99,\"action\":\"injected\"}");
        h.add(position, HashChain.sha256Hex("injected"));

        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, r, h)).isEqualTo(position);
    }

    @ParameterizedTest
    @MethodSource("positions")
    void findsSwappedNeighbours(int position) {
        if (position == LENGTH - 1) {
            return;
        }
        List<String> r = new ArrayList<>(records);
        List<String> h = new ArrayList<>(hashes);
        Collections.swap(r, position, position + 1);
        Collections.swap(h, position, position + 1);

        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, r, h)).isEqualTo(position);
    }

    @ParameterizedTest
    @MethodSource("positions")
    void aRewrittenTailMovesTheHead(int position) {
        List<String> edited = new ArrayList<>(records);
        edited.set(position, "{\"rewritten\":true}");
        List<String> rehashed = chain(HashChain.GENESIS, edited);

        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, edited, rehashed)).isEqualTo(-1);
        assertThat(rehashed.getLast()).isNotEqualTo(hashes.getLast());
    }

    @Test
    void bindsTheChainToItsStart() {
        String otherStart = HashChain.sha256Hex("another segment");

        assertThat(HashChain.firstBrokenLink(otherStart, records, hashes)).isZero();
        assertThat(HashChain.firstBrokenLink(hashes.get(9), records.subList(10, LENGTH), hashes.subList(10, LENGTH)))
                .isEqualTo(-1);
    }

    @Test
    void comparesHashesExactly() {
        List<String> upper = hashes.stream().map(s -> s.toUpperCase(Locale.ROOT)).toList();

        assertThat(HashChain.firstBrokenLink(HashChain.GENESIS, records, upper)).isZero();
    }

    @Test
    void doesNotNormalizeUnicode() {
        String composed = Normalizer.normalize("zażółć", Normalizer.Form.NFC);
        String decomposed = Normalizer.normalize("zażółć", Normalizer.Form.NFD);

        assertThat(HashChain.link(HashChain.GENESIS, composed)).isNotEqualTo(HashChain.link(HashChain.GENESIS, decomposed));
    }

    @Test
    void separatesPreviousHashFromRecord() {
        String prev = HashChain.sha256Hex("p");

        assertThat(HashChain.link(prev, "ab")).isNotEqualTo(HashChain.link(prev + "a", "b"));
        assertThat(HashChain.link(prev, "\nx")).isNotEqualTo(HashChain.link(prev, "x"));
    }

    @Test
    void refusesListsOfDifferentLength() {
        assertThatThrownBy(() -> HashChain.firstBrokenLink(HashChain.GENESIS, records, hashes.subList(1, LENGTH)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void matchesAKnownVector() {
        // printf 'recanta' | sha256sum
        assertThat(HashChain.sha256Hex("recanta"))
                .isEqualTo("8269dac3f2e0b81fe836db1c14b62f080c85a994f7bba61301b5bbd4f6efc86b");
    }

    private static List<String> chain(String start, List<String> records) {
        List<String> out = new ArrayList<>();
        String prev = start;
        for (String record : records) {
            prev = HashChain.link(prev, record);
            out.add(prev);
        }
        return out;
    }
}
