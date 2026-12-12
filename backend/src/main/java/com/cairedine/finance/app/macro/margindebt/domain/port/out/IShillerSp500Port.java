package com.cairedine.finance.app.macro.margindebt.domain.port.out;

import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;

import java.util.List;

/**
 * S&amp;P 500 mensuel de Robert Shiller. Lève {@code ExternalSourceException} en cas d'échec.
 */
public interface IShillerSp500Port {

    List<MonthlyValue> fetchMonthlySp500();
}
