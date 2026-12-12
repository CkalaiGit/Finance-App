package com.cairedine.finance.app.macro.margindebt.domain.port.out;

import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyDebt;

import java.util.List;

/**
 * Dette sur marge publiée par la FINRA. Lève {@code ExternalSourceException} en cas d'échec.
 */
public interface IFinraMarginDebtPort {

    List<MonthlyDebt> fetchMonthlyDebts();
}
