package com.cairedine.finance.app.macro.margindebt.domain.model;

import com.cairedine.finance.app.shared.exceptions.InvalidQueryParameterException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MarginDebtQueryTest {

    @ParameterizedTest
    @ValueSource(doubles = {-10, 0.65, 10})
    void acceptsThresholdWithinBounds(double threshold) {
        assertThatCode(() -> new MarginDebtQuery(AdjustmentMode.REAL, threshold, null, null)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(doubles = {-10.01, 10.01, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsThresholdOutOfBounds(double threshold) {
        assertThatThrownBy(() -> new MarginDebtQuery(AdjustmentMode.REAL, threshold, null, null))
                .isInstanceOf(InvalidQueryParameterException.class);
    }

    @Test
    void rejectsReversedPeriodButAcceptsSingleMonth() {
        YearMonth march = YearMonth.of(2025, 3);
        assertThatThrownBy(() -> new MarginDebtQuery(AdjustmentMode.REAL, 0.65, march, march.minusMonths(1)))
                .isInstanceOf(InvalidQueryParameterException.class);
        assertThatCode(() -> new MarginDebtQuery(AdjustmentMode.REAL, 0.65, march, march)).doesNotThrowAnyException();
    }
}
