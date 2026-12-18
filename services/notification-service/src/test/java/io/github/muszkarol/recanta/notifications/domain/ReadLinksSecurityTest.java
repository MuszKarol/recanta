package io.github.muszkarol.recanta.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class ReadLinksSecurityTest {

    private static final String SECRET = "s3cr3t-read-link-key-of-32-chars!";

    private final ReadLinks links = new ReadLinks(SECRET, "https://recanta.test/");
    private final String token = tokenOf(links.link("ntf_1"));

    @Test
    void acceptsOnlyTheIssuedToken() {
        assertThat(links.valid("ntf_1", token)).isTrue();
        assertThat(new ReadLinks(SECRET, "https://other.test").valid("ntf_1", token)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ntf_2", "NTF_1", "ntf_1 ", " ntf_1", "ntf_1/", "ntf_", "ntf_10", "", "ntf_1\u0000",
            "../ntf_1", "ntf%5F1"})
    void aTokenOpensNoOtherNotification(String id) {
        assertThat(links.valid(id, token)).isFalse();
    }

    @Test
    void anyChangedCharacterBreaksTheToken() {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
        for (int i = 0; i < token.length(); i++) {
            char original = token.charAt(i);
            char other = alphabet.charAt((alphabet.indexOf(original) + 1) % alphabet.length());
            String forged = token.substring(0, i) + other + token.substring(i + 1);

            assertThat(links.valid("ntf_1", forged)).as("position %d", i).isFalse();
        }
    }

    @Test
    void truncatedAndExtendedTokensFail() {
        IntStream.range(0, token.length()).forEach(len ->
                assertThat(links.valid("ntf_1", token.substring(0, len))).as("length %d", len).isFalse());
        assertThat(links.valid("ntf_1", token + "A")).isFalse();
        assertThat(links.valid("ntf_1", token + "=")).isFalse();
        assertThat(links.valid("ntf_1", token + "\u0000")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "null", "undefined", "?", "????????????????????????????????????????????",
            "ąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąąą"})
    void junkTokensFail(String junk) {
        assertThat(links.valid("ntf_1", junk)).isFalse();
    }

    @Test
    void otherEncodingsOfTheSameMacFail() {
        String standard = token.replace('-', '+').replace('_', '/');
        String padded = token + "=".repeat((4 - token.length() % 4) % 4);

        assertThat(links.valid("ntf_1", token.toUpperCase(java.util.Locale.ROOT))).isFalse();
        if (!standard.equals(token)) {
            assertThat(links.valid("ntf_1", standard)).isFalse();
        }
        if (!padded.equals(token)) {
            assertThat(links.valid("ntf_1", padded)).isFalse();
        }
    }

    @Test
    void anotherSecretSignsDifferently() {
        ReadLinks other = new ReadLinks(SECRET.replace('!', '?'), "https://recanta.test");

        assertThat(other.valid("ntf_1", token)).isFalse();
        assertThat(links.valid("ntf_1", tokenOf(other.link("ntf_1")))).isFalse();
    }

    @Test
    void tokensAreUrlSafeAndUnique() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            String t = tokenOf(links.link("ntf_" + i));
            assertThat(t).matches("[A-Za-z0-9_-]{43}");
            seen.add(t);
        }

        assertThat(seen).hasSize(1_000);
    }

    @Test
    void theSameIdAlwaysGetsTheSameToken() {
        assertThat(tokenOf(links.link("ntf_1"))).isEqualTo(token);
    }

    @Test
    void linksPointAtThePublicUrlWithoutDoubleSlashes() {
        assertThat(links.link("ntf_1")).startsWith("https://recanta.test/api/notifications/ntf_1/read?token=");
        assertThat(new ReadLinks(SECRET, "https://recanta.test").link("ntf_1"))
                .isEqualTo(links.link("ntf_1"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 16, 31})
    void refusesShortSecrets(int length) {
        assertThatThrownBy(() -> new ReadLinks("k".repeat(length), "https://recanta.test"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesAMissingSecret() {
        assertThatThrownBy(() -> new ReadLinks(null, "https://recanta.test"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static String tokenOf(String link) {
        return link.substring(link.indexOf("token=") + 6);
    }
}
