package com.cairedine.finance.app.macro.margindebt.domain.port.out;

import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;

import java.util.List;

/**
 * Séries mensuelles de FRED. Lève {@code ExternalSourceException} en cas d'échec.
 */
public interface IFredSeriesPort {

    /** S&amp;P 500, cours de fin de mois. Le mois en cours peut être présent avec son dernier cours connu. */
    List<MonthlyValue> fetchSp500EndOfMonth();

    /** CPI-U désaisonnalisé (CPIAUCSL). Les mois non publiés sont absents. */
    List<MonthlyValue> fetchCpi();
}
