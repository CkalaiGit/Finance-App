package com.cairedine.finance.app.macro.margindebt.application;

import com.cairedine.finance.app.macro.margindebt.domain.model.CollectReport;
import com.cairedine.finance.app.macro.margindebt.domain.model.DataSource;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtData;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyDebt;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;
import com.cairedine.finance.app.macro.margindebt.domain.model.SourceReport;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IFredSeriesPort;
import com.cairedine.finance.app.shared.exceptions.ExternalSourceException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

class CollectMarginDebtDataServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-12T15:00:00.123Z");
    private static final YearMonth OCTOBER = YearMonth.of(2026, 10);

    private final FakeMarginDebtDataStore store = new FakeMarginDebtDataStore();
    private Supplier<List<MonthlyDebt>> finra = () -> List.of(
            new MonthlyDebt(OCTOBER, 1448.36), new MonthlyDebt(OCTOBER.minusMonths(1), 1480.054));
    private Supplier<List<MonthlyValue>> sp500 = () -> List.of(value(2026, 11, 7000), value(2026, 12, 7100));
    private Supplier<List<MonthlyValue>> cpi = () -> List.of(value(2026, 10, 337.476));
    private Supplier<List<MonthlyValue>> shiller = () -> List.of(value(2016, 11, 2164.99), value(2016, 12, 2246.63));

    @Test
    @DisplayName("Rapport dans l'ordre des sources, valeurs triées, mois hors périmètre écartés")
    void collectsEverySource() {
        CollectReport report = collect();

        assertThat(report.collectedAt()).isEqualTo("2026-12-12T15:00:00Z");
        assertThat(report.sources()).containsExactly(
                SourceReport.ok(DataSource.FINRA, 2, YearMonth.of(2026, 9), OCTOBER),
                // décembre 2026 est en cours : pas encore de cours de fin de mois
                SourceReport.ok(DataSource.FRED_SP500, 1, YearMonth.of(2026, 11), YearMonth.of(2026, 11)),
                SourceReport.ok(DataSource.FRED_CPI, 1, OCTOBER, OCTOBER),
                // Shiller n'est utilisé que strictement avant 2016-12
                SourceReport.ok(DataSource.SHILLER_SP500, 1, YearMonth.of(2016, 11), YearMonth.of(2016, 11)));
        assertThat(store.load()).isPresent();
    }

    @Test
    @DisplayName("Une source en échec n'empêche pas les autres et garde ses anciennes données")
    void failedSourceKeepsPreviousData() {
        collect();
        MarginDebtData first = store.load().orElseThrow();
        finra = () -> {
            throw new ExternalSourceException("Timeout après 30 s");
        };
        cpi = () -> List.of(value(2026, 11, 338));

        CollectReport report = collect();

        assertThat(report.sources().getFirst()).isEqualTo(SourceReport.error(DataSource.FINRA, "Timeout après 30 s"));
        assertThat(report.sources().stream().skip(1)).allMatch(source -> source.status() == SourceReport.Status.OK);
        MarginDebtData second = store.load().orElseThrow();
        assertThat(second.debts()).isEqualTo(first.debts());
        assertThat(second.cpi()).containsExactly(value(2026, 11, 338));
    }

    @Test
    @DisplayName("Le message d'une exception imprévue n'est jamais publié")
    void unexpectedErrorMessageIsNotExposed() {
        sp500 = () -> {
            throw new IllegalStateException("GET https://fred/?api_key=secret");
        };

        assertThat(collect().sources().get(1).error()).isEqualTo("Erreur inattendue (IllegalStateException)");
    }

    @Test
    @DisplayName("Réponse vide : la source est en erreur ; tout en échec : rien n'est stocké")
    void nothingStoredWhenEverySourceFails() {
        finra = List::of;
        sp500 = List::of;
        cpi = List::of;
        shiller = List::of;

        assertThat(collect().sources()).allMatch(source -> source.status() == SourceReport.Status.ERROR);
        assertThat(store.load()).isEmpty();
    }

    private CollectReport collect() {
        IFredSeriesPort fred = new IFredSeriesPort() {
            @Override
            public List<MonthlyValue> fetchSp500EndOfMonth() {
                return sp500.get();
            }

            @Override
            public List<MonthlyValue> fetchCpi() {
                return cpi.get();
            }
        };
        return new CollectMarginDebtDataService(finra::get, fred, shiller::get, store,
                Clock.fixed(NOW, ZoneOffset.UTC)).collect();
    }

    private static MonthlyValue value(int year, int month, double value) {
        return new MonthlyValue(YearMonth.of(year, month), value);
    }
}
