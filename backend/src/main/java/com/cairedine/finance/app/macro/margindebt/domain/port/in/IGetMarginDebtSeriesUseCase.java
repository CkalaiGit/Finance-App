package com.cairedine.finance.app.macro.margindebt.domain.port.in;

import com.cairedine.finance.app.macro.margindebt.domain.model.LatestMarginDebt;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtQuery;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtSeries;

/**
 * Consultation du z-score de la dette sur marge.
 * Lève {@code DataNotCollectedException} si rien n'a été collecté, {@code InsufficientHistoryException}
 * ou {@code ZeroStandardDeviationException} si les statistiques ne sont pas calculables.
 */
public interface IGetMarginDebtSeriesUseCase {

    /** Les bornes from et to filtrent les points restitués, pas le calcul des statistiques. */
    MarginDebtSeries getSeries(MarginDebtQuery query);

    /** Dernier point de la série ; les bornes from et to sont ignorées. */
    LatestMarginDebt getLatest(MarginDebtQuery query);
}
