package com.cairedine.finance.app.macro.margindebt.infrastructure.web.mapper;

import com.cairedine.finance.app.macro.margindebt.domain.model.AdjustmentMode;
import com.cairedine.finance.app.macro.margindebt.domain.model.CollectReport;
import com.cairedine.finance.app.macro.margindebt.domain.model.LatestMarginDebt;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtPoint;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtSeries;
import com.cairedine.finance.app.macro.margindebt.domain.model.SeriesStatistics;
import com.cairedine.finance.app.macro.margindebt.domain.model.SourceReport;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto.CollectReportResponse;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto.DataSourcesResponse;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto.LatestMarginDebtResponse;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto.MarginDebtPointResponse;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto.MarginDebtSeriesResponse;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto.SourceReportResponse;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto.StatisticsResponse;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;

/**
 * Convertit le domaine en réponses REST. Seul endroit où les valeurs sont arrondies.
 */
@Component
public class MarginDebtWebMapper {

    private static final DataSourcesResponse SOURCES = new DataSourcesResponse(
            "FINRA", "S&P 500 (Shiller avant 2016-12, FRED ensuite)", "FRED CPIAUCSL");

    public CollectReportResponse toResponse(CollectReport report) {
        return new CollectReportResponse(report.collectedAt(), report.sources().stream().map(this::toResponse).toList());
    }

    public MarginDebtSeriesResponse toResponse(MarginDebtSeries series) {
        SeriesStatistics statistics = series.statistics();
        return new MarginDebtSeriesResponse(
                modeName(series.mode()),
                series.threshold(),
                new StatisticsResponse(round(statistics.mean(), 4), round(statistics.stdDev(), 4), statistics.count()),
                series.points().stream().map(this::toResponse).toList(),
                SOURCES,
                series.collectedAt());
    }

    public LatestMarginDebtResponse toResponse(LatestMarginDebt latest) {
        MarginDebtPoint point = latest.point();
        return new LatestMarginDebtResponse(
                point.month().toString(),
                round(point.zScore(), 2),
                point.sentiment().name(),
                point.sentiment().label(),
                point.dcaPaused(),
                latest.threshold(),
                modeName(latest.mode()),
                point.cpiEstimated());
    }

    private MarginDebtPointResponse toResponse(MarginDebtPoint point) {
        return new MarginDebtPointResponse(
                point.month().toString(),
                round(point.debtBillions(), 1),
                round(point.marketIndex(), 2),
                point.cpi() == null ? null : round(point.cpi(), 3),
                point.cpiEstimated(),
                round(point.ratio() * 100, 2),
                round(point.zScore(), 2),
                point.sentiment().name(),
                point.sentiment().label(),
                point.dcaPaused());
    }

    private SourceReportResponse toResponse(SourceReport report) {
        return new SourceReportResponse(report.source().name(), report.status().name(), report.months(),
                text(report.firstMonth()), text(report.lastMonth()), report.error());
    }

    private static String modeName(AdjustmentMode mode) {
        return switch (mode) {
            case REAL -> "real";
            case NOMINAL -> "nominal";
        };
    }

    private static String text(YearMonth month) {
        return month == null ? null : month.toString();
    }

    private static double round(double value, int decimals) {
        return BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }
}
