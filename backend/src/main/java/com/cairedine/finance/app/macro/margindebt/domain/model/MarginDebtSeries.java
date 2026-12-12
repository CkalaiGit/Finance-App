package com.cairedine.finance.app.macro.margindebt.domain.model;

import java.time.Instant;
import java.time.YearMonth;
import java.util.List;

/**
 * Série calculée, points triés par mois croissant.
 */
public record MarginDebtSeries(
        AdjustmentMode mode,
        double threshold,
        SeriesStatistics statistics,
        List<MarginDebtPoint> points,
        Instant collectedAt
) {

    public MarginDebtSeries {
        points = List.copyOf(points);
    }

    /**
     * Restreint les points à une période (bornes incluses, null = non bornée). Les statistiques ne changent pas.
     */
    public MarginDebtSeries between(YearMonth from, YearMonth to) {
        List<MarginDebtPoint> kept = points.stream()
                .filter(point -> from == null || !point.month().isBefore(from))
                .filter(point -> to == null || !point.month().isAfter(to))
                .toList();
        return new MarginDebtSeries(mode, threshold, statistics, kept, collectedAt);
    }
}
