package com.cairedine.finance.app.macro.margindebt.application;

import com.cairedine.finance.app.macro.margindebt.domain.model.CollectReport;
import com.cairedine.finance.app.macro.margindebt.domain.model.DataSource;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtData;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyDebt;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;
import com.cairedine.finance.app.macro.margindebt.domain.model.SourceReport;
import com.cairedine.finance.app.macro.margindebt.domain.port.in.ICollectMarginDebtDataUseCase;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IFinraMarginDebtPort;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IFredSeriesPort;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IMarginDebtDataStorePort;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IShillerSp500Port;
import com.cairedine.finance.app.macro.margindebt.domain.service.MarginDebtCalculator;
import com.cairedine.finance.app.shared.exceptions.ExternalSourceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Collecte les quatre séries en parallèle. Une source en échec garde ses données précédentes.
 */
@Service
@RequiredArgsConstructor
@Slf4j
class CollectMarginDebtDataService implements ICollectMarginDebtDataUseCase {

    private final IFinraMarginDebtPort finraPort;
    private final IFredSeriesPort fredPort;
    private final IShillerSp500Port shillerPort;
    private final IMarginDebtDataStorePort store;
    private final Clock clock;

    /** Protège la fusion lecture → écriture du stockage entre deux collectes simultanées. */
    private final ReentrantLock mergeLock = new ReentrantLock();

    @Override
    public CollectReport collect() {
        Instant collectedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        YearMonth currentMonth = YearMonth.from(collectedAt.atOffset(ZoneOffset.UTC));

        Outcome<MonthlyDebt> finra;
        Outcome<MonthlyValue> sp500;
        Outcome<MonthlyValue> cpi;
        Outcome<MonthlyValue> shiller;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var finraTask = start(executor, DataSource.FINRA, MonthlyDebt::month, finraPort::fetchMonthlyDebts);
            // Le mois en cours n'a pas encore de cours de fin de mois.
            var sp500Task = start(executor, DataSource.FRED_SP500, MonthlyValue::month,
                    () -> before(currentMonth, fredPort.fetchSp500EndOfMonth()));
            var cpiTask = start(executor, DataSource.FRED_CPI, MonthlyValue::month, fredPort::fetchCpi);
            var shillerTask = start(executor, DataSource.SHILLER_SP500, MonthlyValue::month,
                    () -> before(MarginDebtCalculator.FRED_MARKET_START, shillerPort.fetchMonthlySp500()));
            finra = finraTask.join();
            sp500 = sp500Task.join();
            cpi = cpiTask.join();
            shiller = shillerTask.join();
        }

        List<SourceReport> reports = List.of(finra.report(), sp500.report(), cpi.report(), shiller.report());
        if (reports.stream().anyMatch(report -> report.status() == SourceReport.Status.OK)) {
            merge(finra, sp500, cpi, shiller, collectedAt);
        }
        return new CollectReport(collectedAt, reports);
    }

    private void merge(Outcome<MonthlyDebt> finra, Outcome<MonthlyValue> sp500, Outcome<MonthlyValue> cpi,
                       Outcome<MonthlyValue> shiller, Instant collectedAt) {
        mergeLock.lock();
        try {
            MarginDebtData previous = store.load()
                    .orElseGet(() -> new MarginDebtData(List.of(), List.of(), List.of(), List.of(), collectedAt));
            store.save(new MarginDebtData(
                    finra.valuesOr(previous.debts()),
                    sp500.valuesOr(previous.fredSp500()),
                    shiller.valuesOr(previous.shillerSp500()),
                    cpi.valuesOr(previous.cpi()),
                    collectedAt));
        } finally {
            mergeLock.unlock();
        }
    }

    private static <T> CompletableFuture<Outcome<T>> start(
            ExecutorService executor, DataSource source, Function<T, YearMonth> month, Supplier<List<T>> fetch) {
        return CompletableFuture.supplyAsync(() -> fetch(source, month, fetch), executor);
    }

    private static <T> Outcome<T> fetch(DataSource source, Function<T, YearMonth> month, Supplier<List<T>> fetch) {
        try {
            List<T> values = fetch.get().stream().sorted(Comparator.comparing(month)).toList();
            if (values.isEmpty()) {
                return Outcome.failed(source, "Aucune donnée exploitable");
            }
            log.info("Dette sur marge : {} collectée, {} mois", source, values.size());
            return new Outcome<>(values, SourceReport.ok(source, values.size(),
                    month.apply(values.getFirst()), month.apply(values.getLast())));
        } catch (ExternalSourceException ex) {
            return Outcome.failed(source, ex.getMessage());
        } catch (RuntimeException ex) {
            // Le message d'une exception imprévue peut contenir une URL avec la clé d'API : seul son type est publié.
            return Outcome.failed(source, "Erreur inattendue (" + ex.getClass().getSimpleName() + ")");
        }
    }

    private static List<MonthlyValue> before(YearMonth limit, List<MonthlyValue> values) {
        return values.stream().filter(value -> value.month().isBefore(limit)).toList();
    }

    /** Valeurs d'une source, null en cas d'échec. */
    private record Outcome<T>(List<T> values, SourceReport report) {

        static <T> Outcome<T> failed(DataSource source, String error) {
            log.warn("Dette sur marge : échec de la source {} : {}", source, error);
            return new Outcome<>(null, SourceReport.error(source, error));
        }

        List<T> valuesOr(List<T> previous) {
            return values != null ? values : previous;
        }
    }
}
