package io.github.muszkarol.recanta.privacy.pseudonym;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.privacy.detection.EntityType;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("extended")
class NormalizerExtendedTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "PESEL|44051401359|44051401359",
            "PESEL|440514 01359|44051401359",
            "PESEL|４４０５１４０１３５９|44051401359",
            "PESEL|٤٤٠٥١٤٠١٣٥٩|44051401359",
            "NIP|123-456-32-18|1234563218",
            "NIP|123 456 32 18|1234563218",
            "NIP|１２３-４５６-３２-１８|1234563218",
            "REGON|123456785|123456785",
            "PHONE|+48 600 700 800|600700800",
            "PHONE|+48-600-700-800|600700800",
            "PHONE|600 700 800|600700800",
            "PHONE|６００ ７００ ８００|600700800",
            "IBAN|pl61 1090 1014 0000 0712 1981 2874|PL61109010140000071219812874",
            "IBAN|PL61-1090-1014-0000-0712-1981-2874|PL61109010140000071219812874",
            "ID_CARD|aba 300000|ABA300000",
            "EMAIL|  Jan.Kowalski@Example.PL |jan.kowalski@example.pl",
            "PERSON|  Jan   Kowalski |jan kowalski",
            "LOCATION|Plac  Defilad 1|plac defilad 1"})
    void givesEveryFormattingOfAValueTheSameForm(EntityType type, String raw, String expected) {
        assertThat(Normalizer.normalize(type, raw)).isEqualTo(expected);
    }
}
