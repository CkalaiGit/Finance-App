package com.cairedine.finance.app.macro.margindebt.application;

import com.cairedine.finance.app.macro.margindebt.domain.model.LatestMarginDebt;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtData;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtQuery;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtSeries;
import com.cairedine.finance.app.macro.margindebt.domain.port.in.IGetMarginDebtSeriesUseCase;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IMarginDebtDataStorePort;
import com.cairedine.finance.app.macro.margindebt.domain.service.MarginDebtCalculator;
import com.cairedine.finance.app.shared.exceptions.DataNotCollectedException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Calcule la série à chaque consultation : quelques centaines de points, sans cache à invalider.
 */
@Service
@RequiredArgsConstructor
class GetMarginDebtSeriesService implements IGetMarginDebtSeriesUseCase {

    private final IMarginDebtDataStorePort store;

    @Override
    public MarginDebtSeries getSeries(MarginDebtQuery query) {
        return calculate(query).between(query.from(), query.to());
    }

    @Override
    public LatestMarginDebt getLatest(MarginDebtQuery query) {
        return new LatestMarginDebt(query.mode(), query.threshold(), calculate(query).points().getLast());
    }

    private MarginDebtSeries calculate(MarginDebtQuery query) {
        MarginDebtData data = store.load().orElseThrow(() -> new DataNotCollectedException(
                "Aucune donnée collectée : appelez POST /api/v1/margin-debt/collect"));
        return MarginDebtCalculator.calculate(data, query.mode(), query.threshold());
    }
}
