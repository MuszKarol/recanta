package io.github.muszkarol.recanta.cleaning.clean;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SimHashTest {

    private static final String POLICY = """
            Klient może zwrócić towar zakupiony w sklepie internetowym w ciągu trzydziestu dni od daty doręczenia
            bez podawania przyczyny. Zwrot pieniędzy następuje w ciągu czternastu dni roboczych od otrzymania
            zwracanego towaru na rachunek bankowy wskazany przez klienta w formularzu zwrotu. Koszt odesłania
            towaru ponosi klient, chyba że towar jest wadliwy lub niezgodny z zamówieniem.""";

    private static long hash(String text) {
        return SimHash.of(SimHash.words(text));
    }

    @Test
    void isStableAndIgnoresCaseAndPunctuation() {
        assertThat(hash(POLICY)).isEqualTo(hash(POLICY.toUpperCase().replace(".", " ")));
    }

    @Test
    void smallEditsStayClose() {
        String edited = POLICY.replace("trzydziestu", "trzydziestu (30)");

        assertThat(SimHash.distance(hash(POLICY), hash(edited))).isLessThanOrEqualTo(3);
    }

    @Test
    void differentTextsAreFarApart() {
        String other = """
                Zasady pracy zdalnej obowiązują wszystkich pracowników zatrudnionych na podstawie umowy o pracę.
                Pracownik uzgadnia z przełożonym dni pracy zdalnej z tygodniowym wyprzedzeniem i potwierdza je
                w systemie kadrowym. Pracodawca zapewnia sprzęt oraz pokrywa koszty energii elektrycznej.""";

        assertThat(SimHash.distance(hash(POLICY), hash(other))).isGreaterThan(12);
    }

    @Test
    void fingerprintsWithinThreeBitsShareABand() {
        long a = hash(POLICY);
        long b = a ^ (1L << 3) ^ (1L << 20) ^ (1L << 40);

        boolean shared = false;
        for (int i = 0; i < SimHash.BANDS; i++) {
            shared |= SimHash.band(a, i) == SimHash.band(b, i);
        }
        assertThat(shared).isTrue();
    }
}
