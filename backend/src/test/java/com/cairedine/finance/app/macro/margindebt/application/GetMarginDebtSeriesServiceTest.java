package com.cairedine.finance.app.macro.margindebt.application;

import com.cairedine.finance.app.macro.margindebt.domain.model.AdjustmentMode;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtData;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtPoint;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtQuery;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtSeries;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyDebt;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;
import com.cairedine.finance.app.shared.exceptions.DataNotCollectedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GetMarginDebtSeriesServiceTest {

    private static final YearMonth START = YearMonth.of(2020, 1);

    private final FakeMarginDebtDataStore store = new FakeMarginDebtDataStore();
    private final GetMarginDebtSeriesService service = new GetMarginDebtSeriesService(store);

    @Test
    void failsWhenNothingWasCollected() {
        assertThatThrownBy(() -> service.getSeries(query(null, null)))
                .isInstanceOf(DataNotCollectedException.class)
                .hasMessageContaining("POST /api/v1/margin-debt/collect");
        assertThatThrownBy(() -> service.getLatest(query(null, null))).isInstanceOf(DataNotCollectedException.class);
    }

    @Test
    @DisplayName("from/to filtrent les points sans changer les statistiques ni les z-scores")
    void periodFiltersOutputOnly() {
        store.save(data());
        MarginDebtSeries full = service.getSeries(query(null, null));

        MarginDebtSeries filtered = service.getSeries(query(YearMonth.of(2021, 6), YearMonth.of(2021, 8)));

        assertThat(full.points()).hasSize(36);
        assertThat(filtered.points()).isEqualTo(full.points().subList(5, 8));
        assertThat(filtered.points()).extracting(MarginDebtPoint::month)
                .containsExactly(YearMonth.of(2021, 6), YearMonth.of(2021, 7), YearMonth.of(2021, 8));
        assertThat(filtered.statistics()).isEqualTo(full.statistics());
    }

    @Test
    void latestIsTheLastPointOfTheSeries() {
        store.save(data());

        var latest = service.getLatest(query(null, null));

        assertThat(latest.point()).isEqualTo(service.getSeries(query(null, null)).points().getLast());
        assertThat(latest.mode()).isEqualTo(AdjustmentMode.NOMINAL);
        assertThat(latest.threshold()).isEqualTo(0.65);
    }

    private static MarginDebtQuery query(YearMonth from, YearMonth to) {
        return new MarginDebtQuery(AdjustmentMode.NOMINAL, 0.65, from, to);
    }

    private static MarginDebtData data() {
        List<MonthlyDebt> debts = IntStream.range(0, 48)
                .mapToObj(i -> new MonthlyDebt(START.plusMonths(i), 500 + i * i)).toList();
        List<MonthlyValue> market = IntStream.range(0, 48)
                .mapToObj(i -> new MonthlyValue(START.plusMonths(i), 3000)).toList();
        return new MarginDebtData(debts, market, List.of(), List.of(), Instant.EPOCH);
    }
}
