package com.cairedine.finance.app.macro.margindebt.domain.service;

import com.cairedine.finance.app.macro.margindebt.domain.model.AdjustmentMode;
import com.cairedine.finance.app.macro.margindebt.domain.model.CpiValue;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtData;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtPoint;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtSeries;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;
import com.cairedine.finance.app.macro.margindebt.domain.model.Sentiment;
import com.cairedine.finance.app.macro.margindebt.domain.model.SeriesStatistics;
import com.cairedine.finance.app.shared.exceptions.InsufficientHistoryException;
import com.cairedine.finance.app.shared.exceptions.ZeroStandardDeviationException;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Z-score de la dette sur marge, méthode Current Market Valuation.
 * <pre>
 * réel    : ratio(t) = (D(t) − D(t−12) × CPI(t) / CPI(t−12)) / M(t)
 * nominal : ratio(t) = (D(t) − D(t−12)) / M(t)
 * z(t)    = (ratio(t) − moyenne) / écart-type échantillon (n−1)
 * </pre>
 * Un mois dont une donnée nécessaire manque n'a pas de point.
 */
public final class MarginDebtCalculator {

    /** Premier mois où l'indice de marché vient de FRED ; Shiller est utilisé strictement avant. */
    public static final YearMonth FRED_MARKET_START = YearMonth.of(2016, 12);

    /** Nombre minimal de points pour calculer des statistiques. */
    public static final int MIN_POINTS = 24;

    /** En dessous, l'écart-type n'est que du bruit d'arrondi. */
    private static final double ZERO_STD_DEV = 1e-12;

    private static final int YEAR = 12;

    private MarginDebtCalculator() {
    }

    /**
     * @throws InsufficientHistoryException   si moins de {@value #MIN_POINTS} points sont calculables
     * @throws ZeroStandardDeviationException si le ratio est constant
     */
    public static MarginDebtSeries calculate(MarginDebtData data, AdjustmentMode mode, double threshold) {
        List<RatioPoint> ratios = ratios(data, mode);
        SeriesStatistics statistics = statistics(ratios.stream().mapToDouble(RatioPoint::ratio).toArray());
        List<MarginDebtPoint> points = ratios.stream()
                .map(ratio -> toPoint(ratio, statistics, threshold))
                .toList();
        return new MarginDebtSeries(mode, threshold, statistics, points, data.collectedAt());
    }

    static SeriesStatistics statistics(double[] ratios) {
        int count = ratios.length;
        if (count < MIN_POINTS) {
            throw new InsufficientHistoryException(
                    "Historique insuffisant : %d points calculables, %d requis".formatted(count, MIN_POINTS));
        }
        double sum = 0;
        for (double ratio : ratios) {
            sum += ratio;
        }
        double mean = sum / count;
        double squares = 0;
        for (double ratio : ratios) {
            squares += (ratio - mean) * (ratio - mean);
        }
        double stdDev = Math.sqrt(squares / (count - 1));
        if (stdDev < ZERO_STD_DEV) {
            throw new ZeroStandardDeviationException("Écart-type nul : le ratio est constant, le z-score n'est pas défini");
        }
        return new SeriesStatistics(mean, stdDev, count);
    }

    private static List<RatioPoint> ratios(MarginDebtData data, AdjustmentMode mode) {
        NavigableMap<YearMonth, Double> debts = new TreeMap<>();
        data.debts().forEach(debt -> debts.put(debt.month(), debt.billions()));
        Map<YearMonth, Double> market = market(data);
        Map<YearMonth, CpiValue> cpi = CpiGapFiller.fill(data.cpi());

        List<RatioPoint> points = new ArrayList<>();
        debts.forEach((month, debt) -> {
            Double yearAgoDebt = debts.get(month.minusMonths(YEAR));
            Double index = market.get(month);
            if (yearAgoDebt == null || index == null) {
                return;
            }
            CpiValue current = cpi.get(month);
            double inflation = 1;
            boolean estimated = false;
            if (mode == AdjustmentMode.REAL) {
                CpiValue yearAgo = cpi.get(month.minusMonths(YEAR));
                if (current == null || yearAgo == null) {
                    return;
                }
                inflation = current.value() / yearAgo.value();
                estimated = current.estimated() || yearAgo.estimated();
            }
            double ratio = (debt - yearAgoDebt * inflation) / index;
            points.add(new RatioPoint(month, debt, index, current == null ? null : current.value(), estimated, ratio));
        });
        return points;
    }

    private static Map<YearMonth, Double> market(MarginDebtData data) {
        Map<YearMonth, Double> market = new HashMap<>();
        for (MonthlyValue value : data.shillerSp500()) {
            if (value.month().isBefore(FRED_MARKET_START)) {
                market.put(value.month(), value.value());
            }
        }
        for (MonthlyValue value : data.fredSp500()) {
            if (!value.month().isBefore(FRED_MARKET_START)) {
                market.put(value.month(), value.value());
            }
        }
        return market;
    }

    private static MarginDebtPoint toPoint(RatioPoint point, SeriesStatistics statistics, double threshold) {
        double zScore = (point.ratio() - statistics.mean()) / statistics.stdDev();
        return new MarginDebtPoint(point.month(), point.debt(), point.index(), point.cpi(), point.cpiEstimated(),
                point.ratio(), zScore, Sentiment.fromZScore(zScore), zScore > threshold);
    }

    private record RatioPoint(YearMonth month, double debt, double index, Double cpi, boolean cpiEstimated, double ratio) {
    }
}
