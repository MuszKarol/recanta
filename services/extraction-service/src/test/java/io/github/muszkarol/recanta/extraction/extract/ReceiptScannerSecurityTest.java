package io.github.muszkarol.recanta.extraction.extract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

@Tag("extended")
@Tag("security")
class ReceiptScannerSecurityTest {

    private static final String SIGNATURE = "c2lnbmF0dXJlLXRoYXQtaXMtbm90LWNoZWNrZWQtaGVyZQ";

    private final ReceiptScanner scanner = new ReceiptScanner(JsonMapper.builder().build());

    @Test
    void findsReceiptsOfTheTenantInAnyContext() {
        String r1 = receipt("acme", "ans_1");
        String r2 = receipt("acme", "ans_2");
        String text = "Answer receipt: " + r1 + ".\n(" + r2 + ") and again " + r1 + " in https://t.example/?r=" + r2;

        assertThat(scanner.answerIds(text, "acme")).containsExactly("ans_1", "ans_2");
    }

    @Test
    void ignoresReceiptsOfOtherTenants() {
        String text = receipt("globex", "ans_9") + " " + receipt("ACME", "ans_8") + " " + receipt("acme ", "ans_7")
                + " " + receipt("", "ans_6");

        assertThat(scanner.answerIds(text, "acme")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"JWT", "recanta-receipt", "RECANTA-RECEIPT+JWS", "recanta-receipt+jws ", ""})
    void ignoresOtherTokenTypes(String typ) {
        assertThat(scanner.answerIds(token(header(typ), claims("acme", "ans_1")), "acme")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"usr_1", "ANS_1", "ans", "chk_1", " ans_1", ""})
    void ignoresSubjectsThatAreNotAnswers(String sub) {
        assertThat(scanner.answerIds(receipt("acme", sub), "acme")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"tid\":[\"acme\"],\"sub\":\"ans_1\"}", "{\"tid\":{\"x\":\"acme\"},\"sub\":\"ans_1\"}",
            "{\"tid\":\"acme\",\"sub\":[\"ans_1\"]}", "{\"tid\":\"acme\",\"sub\":1}", "[1,2,3]", "\"string\"",
            "{\"tid\":\"acme\"", "{\"tid\":\"acme\",\"sub\":\"ans_1\",\"tid\":\"globex\"}"})
    void survivesMalformedClaims(String claimsJson) {
        String text = token(header("recanta-receipt+jws"), b64("{\"pad\":\"xxxxxxxxxxxx\"," + claimsJson.substring(1)))
                + " " + token(header("recanta-receipt+jws"), b64(claimsJson + "                    "));

        assertThat(scanner.answerIds(text, "acme")).allMatch(id -> id.startsWith("ans_"));
    }

    @Test
    void survivesBrokenBase64AndBinaryNoise() {
        String text = "eyJ!!!!!!!!!!!!.eyJ@@@@@@@@@@@.xxxxxxxxxxxxxxxxxxxxxxxx eyJhbGciOi.eyJzdWIiOiJ.c2lnbmF0dXJlc2lnbmF0dXJl "
                + "eyJ" + "A".repeat(50) + ".eyJ" + "_".repeat(50) + "." + "-".repeat(50) + " \u0000\uFFFF";

        assertThat(scanner.answerIds(text, "acme")).isEmpty();
    }

    @Test
    void stopsAtOneHundredReceipts() {
        String text = IntStream.range(0, 500).mapToObj(i -> receipt("acme", "ans_" + i))
                .collect(Collectors.joining(" "));

        assertThat(scanner.answerIds(text, "acme")).hasSize(100).first().isEqualTo("ans_0");
    }

    @Test
    void staysFastOnHostileText() {
        String runs = "eyJ".repeat(300_000);
        String almost = ("eyJ" + "a".repeat(20) + ".").repeat(40_000);
        String dots = ("eyJaaaaaaaaaaaa.eyJbbbbbbbbbbbb.").repeat(30_000);

        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertThat(scanner.answerIds(runs, "acme")).isEmpty();
            assertThat(scanner.answerIds(almost, "acme")).isEmpty();
            assertThat(scanner.answerIds(dots, "acme")).isEmpty();
        });
    }

    private static String receipt(String tenant, String answerId) {
        return token(header("recanta-receipt+jws"), claims(tenant, answerId));
    }

    private static String header(String typ) {
        return b64("{\"alg\":\"EdDSA\",\"typ\":\"" + typ + "\",\"kid\":\"k1\"}");
    }

    private static String claims(String tenant, String answerId) {
        return b64("{\"iss\":\"recanta\",\"sub\":\"" + answerId + "\",\"tid\":\"" + tenant + "\",\"agt\":\"bot\"}");
    }

    private static String token(String header, String claims) {
        return header + "." + claims + "." + SIGNATURE;
    }

    private static String b64(String json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
