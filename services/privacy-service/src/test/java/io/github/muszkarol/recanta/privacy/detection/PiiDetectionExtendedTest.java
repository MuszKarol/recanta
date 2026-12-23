package io.github.muszkarol.recanta.privacy.detection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.math.BigInteger;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
class PiiDetectionExtendedTest {

    private static final int CASES = 400;

    private final PiiAnalyzer analyzer = new PiiAnalyzer(PatternRecognizer.polishDefaults());
    private final Random random = new Random(20_261_217L);

    @Test
    void findsEveryValidPesel() {
        for (int i = 0; i < CASES; i++) {
            String pesel = pesel();
            assertThat(found("Klient o numerze PESEL " + pesel + ", zgłoszenie z dnia.")).as(pesel)
                    .containsExactly("PESEL=" + pesel);
        }
    }

    @Test
    void ignoresAPeselWithAnyDigitChanged() {
        for (int i = 0; i < CASES / 4; i++) {
            String pesel = pesel();
            for (int pos = 0; pos < 11; pos++) {
                String broken = replaceDigit(pesel, pos);
                assertThat(found("PESEL " + broken)).as(broken).doesNotContain("PESEL=" + broken);
            }
        }
    }

    @Test
    void findsEveryValidNipWrittenEitherWay() {
        for (int i = 0; i < CASES; i++) {
            String nip = nip();
            String dashed = nip.substring(0, 3) + "-" + nip.substring(3, 6) + "-" + nip.substring(6, 8) + "-"
                    + nip.substring(8);
            assertThat(found("NIP: " + nip + ".")).as(nip).containsExactly("NIP=" + nip);
            assertThat(found("NIP " + dashed + " firmy")).as(dashed).containsExactly("NIP=" + dashed);
        }
    }

    @Test
    void ignoresANipWithAnyDigitChanged() {
        for (int i = 0; i < CASES / 4; i++) {
            String nip = nip();
            for (int pos = 0; pos < 10; pos++) {
                String broken = replaceDigit(nip, pos);
                assertThat(found("NIP " + broken)).as(broken).doesNotContain("NIP=" + broken);
            }
        }
    }

    @Test
    void findsEveryValidRegon() {
        for (int i = 0; i < CASES; i++) {
            String short9 = regon9();
            String long14 = regon14();
            assertThat(found("REGON " + short9)).as(short9).containsExactly("REGON=" + short9);
            assertThat(found("REGON " + long14)).as(long14).containsExactly("REGON=" + long14);
        }
    }

    @Test
    void findsEveryValidPolishIbanInAnyLayout() {
        for (int i = 0; i < CASES; i++) {
            String iban = iban();
            String spaced = iban.substring(0, 4) + IntStream.range(0, 6)
                    .mapToObj(g -> " " + iban.substring(4 + g * 4, 8 + g * 4)).collect(Collectors.joining());
            String digits = iban.substring(2);
            assertThat(found("konto " + iban)).as(iban).containsExactly("IBAN=" + iban);
            assertThat(found("konto " + spaced)).as(spaced).containsExactly("IBAN=" + spaced);
            assertThat(found("konto " + digits)).as(digits).containsExactly("IBAN=" + digits);
        }
    }

    @Test
    void ignoresAnIbanWithAnyDigitChanged() {
        for (int i = 0; i < CASES / 8; i++) {
            String iban = iban();
            for (int pos = 2; pos < iban.length(); pos++) {
                String broken = replaceDigit(iban, pos);
                assertThat(found("konto " + broken)).as(broken).doesNotContain("IBAN=" + broken);
            }
        }
    }

    @Test
    void findsEveryValidIdCard() {
        for (int i = 0; i < CASES; i++) {
            String card = idCard();
            assertThat(found("Dowód " + card + " ważny")).as(card).containsExactly("ID_CARD=" + card);
            String spaced = card.substring(0, 3) + " " + card.substring(3);
            assertThat(found("Dowód " + spaced)).as(spaced).containsExactly("ID_CARD=" + spaced);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"jan.kowalski@example.pl", "a@b.co", "first+tag@sub.domain.example.com",
            "UPPER@EXAMPLE.COM", "o'brien@example.ie", "x_y-z%1@ex-ample.org", "123@456.io"})
    void findsEmails(String email) {
        String local = email.contains("'") ? email.substring(email.indexOf('\'') + 1) : email;

        assertThat(found("Kontakt: <" + email + ">, dzięki.")).contains("EMAIL=" + local);
    }

    @ParameterizedTest
    @ValueSource(strings = {"+48 600 700 800", "+48600700800", "600 700 800", "600-700-800", "+48-600-700-800"})
    void findsPhones(String phone) {
        assertThat(found("tel. " + phone + " (po 16)")).containsExactly("PHONE=" + phone);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Zamówienie 2024-11-05 na kwotę 1 234,56 zł", "Wersja 1.2.3.4, build 20241105",
            "ISBN 978-83-01-00000-1", "Rok 1999, strona 12 z 300", "Kod pocztowy 00-950 Warszawa"})
    void reportsNothingInOrdinaryNumbers(String text) {
        assertThat(found(text)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"\uFF10", "\u0660", "\u06F0", "\u0966"})
    void findsPeselsWrittenWithOtherDigitSets(String zero) {
        String pesel = pesel();
        String disguised = pesel.chars().mapToObj(c -> String.valueOf((char) (zero.charAt(0) + c - '0')))
                .collect(Collectors.joining());

        assertThat(found("PESEL " + disguised)).containsExactly("PESEL=" + disguised);
    }

    @Test
    void staysFastOnHostileText() {
        String longWord = "a".repeat(200_000);
        String almostEmails = "a.".repeat(100_000) + "@";
        String digits = "1".repeat(200_000);
        String spacedDigits = "123 ".repeat(50_000);

        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertThat(analyzer.analyze(longWord, "pl")).isEmpty();
            assertThat(analyzer.analyze(almostEmails, "pl")).isEmpty();
            assertThat(analyzer.analyze(digits, "pl")).isEmpty();
            analyzer.analyze(spacedDigits, "pl");
        });
    }

    @Test
    void staysFastWithManyFindings() {
        String text = IntStream.range(0, 50_000).mapToObj(i -> "+48 600 " + String.format("%03d %03d", i / 1000, i % 1000))
                .collect(Collectors.joining(", "));

        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> assertThat(analyzer.analyze(text, "pl")).hasSize(50_000));
    }

    private List<String> found(String text) {
        return analyzer.analyze(text, "pl").stream().map(f -> f.type() + "=" + text.substring(f.start(), f.end()))
                .toList();
    }

    private String replaceDigit(String value, int position) {
        char original = value.charAt(position);
        char other = (char) ('0' + (original - '0' + 1 + random.nextInt(9)) % 10);
        return value.substring(0, position) + other + value.substring(position + 1);
    }

    private String digits(int count) {
        return random.ints(count, 0, 10).mapToObj(Integer::toString).collect(Collectors.joining());
    }

    private String pesel() {
        LocalDate date = LocalDate.of(1900, 1, 1).plusDays(random.nextInt(365 * 200));
        int month = date.getMonthValue() + (date.getYear() >= 2000 ? 20 : 0);
        String body = String.format("%02d%02d%02d", date.getYear() % 100, month, date.getDayOfMonth()) + digits(4);
        int[] weights = {1, 3, 7, 9, 1, 3, 7, 9, 1, 3};
        int sum = 0;
        for (int i = 0; i < 10; i++) {
            sum += weights[i] * (body.charAt(i) - '0');
        }
        return body + (10 - sum % 10) % 10;
    }

    private String nip() {
        while (true) {
            String body = digits(9);
            int control = weighted(body, new int[] {6, 5, 7, 2, 3, 4, 5, 6, 7}) % 11;
            if (control != 10) {
                return body + control;
            }
        }
    }

    private String regon9() {
        String body = digits(8);
        int control = weighted(body, new int[] {8, 9, 2, 3, 4, 5, 6, 7}) % 11;
        return body + (control == 10 ? 0 : control);
    }

    private String regon14() {
        String body = regon9() + digits(4);
        int control = weighted(body, new int[] {2, 4, 8, 5, 0, 9, 7, 3, 6, 1, 2, 4, 8}) % 11;
        return body + (control == 10 ? 0 : control);
    }

    private String iban() {
        String bban = digits(24);
        int check = 98 - new BigInteger(bban + "252100").mod(BigInteger.valueOf(97)).intValue();
        return "PL" + String.format("%02d", check) + bban;
    }

    private String idCard() {
        String letters = random.ints(3, 'A', 'Z' + 1).mapToObj(c -> String.valueOf((char) c))
                .collect(Collectors.joining());
        String tail = digits(5);
        String draft = letters + "0" + tail;
        int[] weights = {7, 3, 1, 0, 7, 3, 1, 7, 3};
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            char c = draft.charAt(i);
            sum += weights[i] * (Character.isLetter(c) ? c - 'A' + 10 : c - '0');
        }
        return letters + sum % 10 + tail;
    }

    private static int weighted(String digits, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += weights[i] * (digits.charAt(i) - '0');
        }
        return sum;
    }
}
