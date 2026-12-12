package com.cairedine.finance.app.macro.margindebt.domain.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class SentimentTest {

    @ParameterizedTest(name = "z = {0} → {1}")
    @DisplayName("Bornes exactes des statuts")
    @CsvSource({
            "2,       TRES_OPTIMISTE,  Très optimiste",
            "1.9999,  OPTIMISTE,       Optimiste",
            "1,       OPTIMISTE,       Optimiste",
            "0.9999,  NEUTRE,          Neutre",
            "0,       NEUTRE,          Neutre",
            "-0.9999, NEUTRE,          Neutre",
            "-1,      PESSIMISTE,      Pessimiste",
            "-1.9999, PESSIMISTE,      Pessimiste",
            "-2,      TRES_PESSIMISTE, Très pessimiste"
    })
    void classifiesAtExactBounds(double zScore, Sentiment expected, String label) {
        assertThat(Sentiment.fromZScore(zScore)).isEqualTo(expected);
        assertThat(expected.label()).isEqualTo(label);
    }
}
