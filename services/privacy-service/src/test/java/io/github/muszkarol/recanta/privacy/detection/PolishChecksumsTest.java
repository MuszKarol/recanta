package io.github.muszkarol.recanta.privacy.detection;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PolishChecksumsTest {

    @ParameterizedTest
    @CsvSource({"44051401359,true", "44051401358,false", "02270803624,true", "44133101359,false", "4405140135,false"})
    void pesel(String value, boolean valid) {
        assertThat(PolishChecksums.pesel(value)).isEqualTo(valid);
    }

    @ParameterizedTest
    @CsvSource({"1234563218,true", "1234563211,false", "5260250274,true"})
    void nip(String value, boolean valid) {
        assertThat(PolishChecksums.nip(value)).isEqualTo(valid);
    }

    @ParameterizedTest
    @CsvSource({"123456785,true", "123456786,false", "12345678512347,true"})
    void regon(String value, boolean valid) {
        assertThat(PolishChecksums.regon(value)).isEqualTo(valid);
    }

    @ParameterizedTest
    @CsvSource({"PL61109010140000071219812874,true", "PL61109010140000071219812875,false",
            "DE89370400440532013000,true"})
    void iban(String value, boolean valid) {
        assertThat(PolishChecksums.iban(value)).isEqualTo(valid);
    }

    @ParameterizedTest
    @CsvSource({"ABA300000,true", "ABA400000,false"})
    void idCard(String value, boolean valid) {
        assertThat(PolishChecksums.idCard(value)).isEqualTo(valid);
    }
}
