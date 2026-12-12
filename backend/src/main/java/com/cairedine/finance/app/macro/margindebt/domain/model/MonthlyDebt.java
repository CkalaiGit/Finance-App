package com.cairedine.finance.app.macro.margindebt.domain.model;

import java.time.YearMonth;

/**
 * Dette sur marge d'un mois, en milliards de dollars.
 */
public record MonthlyDebt(YearMonth month, double billions) {
}
