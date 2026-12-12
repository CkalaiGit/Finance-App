package com.cairedine.finance.app.macro.margindebt.domain.service;

import com.cairedine.finance.app.macro.margindebt.domain.model.CpiValue;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class CpiGapFillerTest {

    @Test
    @DisplayName("Octobre 2025 non publié : interpolation géométrique, marquée estimée")
    void interpolatesSingleMissingMonth() {
        var filled = CpiGapFiller.fill(List.of(cpi(2025, 9, 324.245), cpi(2025, 11, 325.063)));

        CpiValue october = filled.get(YearMonth.of(2025, 10));
        assertThat(october.value()).isCloseTo(324.654, within(0.0005));
        assertThat(october.estimated()).isTrue();
        assertThat(filled.get(YearMonth.of(2025, 9))).isEqualTo(new CpiValue(324.245, false));
        assertThat(filled.get(YearMonth.of(2025, 11))).isEqualTo(new CpiValue(325.063, false));
    }

    @Test
    @DisplayName("Un trou de deux mois n'est pas comblé, ni les mois hors de la série")
    void leavesLongerGapsOpen() {
        var filled = CpiGapFiller.fill(List.of(cpi(2025, 1, 100), cpi(2025, 4, 103)));

        assertThat(filled).containsOnlyKeys(YearMonth.of(2025, 1), YearMonth.of(2025, 4));
    }

    private static MonthlyValue cpi(int year, int month, double value) {
        return new MonthlyValue(YearMonth.of(year, month), value);
    }
}
