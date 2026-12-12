package com.cairedine.finance.app.macro.margindebt.domain.service;

import com.cairedine.finance.app.macro.margindebt.domain.model.AdjustmentMode;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtData;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtPoint;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtSeries;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyDebt;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;
import com.cairedine.finance.app.macro.margindebt.domain.model.SeriesStatistics;
import com.cairedine.finance.app.shared.exceptions.InsufficientHistoryException;
import com.cairedine.finance.app.shared.exceptions.ZeroStandardDeviationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * Jeu écrit à la main, 36 mois à partir de 2020-01, indice de marché constant à 1000.
 * <pre>
 * mois       1er, 3e, 5e...   2e, 4e, 6e...   CPI
 * année 1    D = 100          D = 100         100
 * année 2    D = 110          D = 130         110
 * année 3    D = 120          D = 160         110
 * </pre>
 */
class MarginDebtCalculatorTest {

    private static final YearMonth START = YearMonth.of(2020, 1);
    private static final double[][] DEBT = {{100, 100}, {110, 130}, {120, 160}};
    private static final double[] CPI = {100, 110, 110};

    @Test
    @DisplayName("Nominal : (110−100)/1000 = 0,01 et (130−100)/1000 = 0,03")
    void nominalFormula() {
        MarginDebtSeries series = MarginDebtCalculator.calculate(handWritten(36), AdjustmentMode.NOMINAL, 0.65);

        assertThat(series.points()).hasSize(24);
        assertThat(series.points().getFirst().month()).isEqualTo(YearMonth.of(2021, 1));
        assertThat(ratio(series, 0)).isCloseTo(0.01, within(1e-12));
        assertThat(ratio(series, 1)).isCloseTo(0.03, within(1e-12));
        // 12 ratios à 0,01 et 12 à 0,03 : moyenne 0,02 ; somme des carrés 24 × 0,01² = 0,0024 ; √(0,0024/23) = 0,0102151
        assertThat(series.statistics().mean()).isCloseTo(0.02, within(1e-12));
        assertThat(series.statistics().stdDev()).isCloseTo(0.0102151, within(1e-7));
        assertThat(series.statistics().count()).isEqualTo(24);
        // z = ±0,01 / 0,0102151 = ±0,978945
        assertThat(series.points().get(0).zScore()).isCloseTo(-0.978945, within(1e-5));
        assertThat(series.points().get(1).zScore()).isCloseTo(0.978945, within(1e-5));
    }

    @Test
    @DisplayName("Réel : la dette d'il y a douze mois est multipliée par CPI(t)/CPI(t−12)")
    void realFormula() {
        MarginDebtSeries series = MarginDebtCalculator.calculate(handWritten(36), AdjustmentMode.REAL, 0.65);

        // Année 2, inflation 110/100 : (110 − 100×1,1)/1000 = 0 et (130 − 110)/1000 = 0,02
        assertThat(ratio(series, 0)).isCloseTo(0, within(1e-12));
        assertThat(ratio(series, 1)).isCloseTo(0.02, within(1e-12));
        // Année 3, inflation 1 : (120−110)/1000 = 0,01 et (160−130)/1000 = 0,03
        assertThat(ratio(series, 12)).isCloseTo(0.01, within(1e-12));
        assertThat(ratio(series, 13)).isCloseTo(0.03, within(1e-12));
        // Moyenne 0,015 ; carrés 6 × 2 × (0,015² + 0,005²) = 0,003 ; √(0,003/23) = 0,0114208
        assertThat(series.statistics().mean()).isCloseTo(0.015, within(1e-12));
        assertThat(series.statistics().stdDev()).isCloseTo(0.0114208, within(1e-7));
    }

    @Test
    @DisplayName("L'écart-type divise par n−1 (n donnerait 1)")
    void sampleStandardDeviation() {
        double[] values = new double[24];
        for (int i = 0; i < values.length; i++) {
            values[i] = i % 2 == 0 ? 4 : 6;
        }

        SeriesStatistics statistics = MarginDebtCalculator.statistics(values);

        assertThat(statistics.mean()).isEqualTo(5);
        assertThat(statistics.stdDev()).isCloseTo(Math.sqrt(24.0 / 23), within(1e-12));
    }

    @Test
    void requiresTwentyFourPoints() {
        assertThatThrownBy(() -> MarginDebtCalculator.calculate(handWritten(35), AdjustmentMode.REAL, 0.65))
                .isInstanceOf(InsufficientHistoryException.class)
                .hasMessageContaining("23");
    }

    @Test
    @DisplayName("Ratio constant, y compris à un arrondi binaire près : écart-type nul")
    void rejectsZeroStandardDeviation() {
        double[] constant = new double[25];
        Arrays.fill(constant, 0.1);
        constant[3] = 0.1 + 1e-17 + Math.ulp(0.1);

        assertThatThrownBy(() -> MarginDebtCalculator.statistics(constant))
                .isInstanceOf(ZeroStandardDeviationException.class);
    }

    @Test
    @DisplayName("dcaPaused = z > seuil, strictement")
    void pausesStrictlyAboveThreshold() {
        MarginDebtData data = handWritten(36);
        double z = MarginDebtCalculator.calculate(data, AdjustmentMode.REAL, 0.65).points().getLast().zScore();

        assertThat(lastPoint(data, z).dcaPaused()).isFalse();
        assertThat(lastPoint(data, Math.nextDown(z)).dcaPaused()).isTrue();
    }

    @Test
    @DisplayName("Un CPI interpolé marque les points t et t+12, en mode réel seulement")
    void flagsPointsUsingEstimatedCpi() {
        MarginDebtData complete = handWritten(36);
        YearMonth missing = YearMonth.of(2021, 5);
        MarginDebtData data = new MarginDebtData(complete.debts(), complete.fredSp500(), List.of(),
                complete.cpi().stream().filter(cpi -> !cpi.month().equals(missing)).toList(), complete.collectedAt());

        MarginDebtSeries real = MarginDebtCalculator.calculate(data, AdjustmentMode.REAL, 0.65);
        assertThat(real.points()).hasSize(24);
        assertThat(real.points().stream().filter(MarginDebtPoint::cpiEstimated).map(MarginDebtPoint::month))
                .containsExactly(missing, missing.plusMonths(12));

        MarginDebtSeries nominal = MarginDebtCalculator.calculate(data, AdjustmentMode.NOMINAL, 0.65);
        assertThat(nominal.points()).noneMatch(MarginDebtPoint::cpiEstimated);
    }

    @Test
    @DisplayName("Marché : Shiller strictement avant 2016-12, FRED à partir de 2016-12")
    void splicesMarketSources() {
        List<MonthlyDebt> debts = new ArrayList<>();
        List<MonthlyValue> shiller = new ArrayList<>();
        List<MonthlyValue> fred = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            YearMonth month = YearMonth.of(2015, 1).plusMonths(i);
            debts.add(new MonthlyDebt(month, 100 + i * i));
            shiller.add(new MonthlyValue(month, 1000));
            fred.add(new MonthlyValue(month, 2000));
        }
        MarginDebtData data = new MarginDebtData(debts, fred, shiller, List.of(), Instant.EPOCH);

        assertThat(MarginDebtCalculator.calculate(data, AdjustmentMode.NOMINAL, 0.65).points())
                .allSatisfy(point -> assertThat(point.marketIndex())
                        .isEqualTo(point.month().isBefore(YearMonth.of(2016, 12)) ? 1000 : 2000));
    }

    private static MarginDebtPoint lastPoint(MarginDebtData data, double threshold) {
        return MarginDebtCalculator.calculate(data, AdjustmentMode.REAL, threshold).points().getLast();
    }

    private static double ratio(MarginDebtSeries series, int index) {
        return series.points().get(index).ratio();
    }

    private static MarginDebtData handWritten(int months) {
        List<MonthlyDebt> debts = new ArrayList<>();
        List<MonthlyValue> market = new ArrayList<>();
        List<MonthlyValue> cpi = new ArrayList<>();
        for (int i = 0; i < months; i++) {
            YearMonth month = START.plusMonths(i);
            debts.add(new MonthlyDebt(month, DEBT[i / 12][i % 2]));
            market.add(new MonthlyValue(month, 1000));
            cpi.add(new MonthlyValue(month, CPI[i / 12]));
        }
        return new MarginDebtData(debts, market, List.of(), cpi, Instant.EPOCH);
    }
}
