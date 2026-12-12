package com.cairedine.finance.app.macro.margindebt.domain.model;

import java.time.YearMonth;

/**
 * Valeur mensuelle d'une série (indice de marché ou CPI).
 */
public record MonthlyValue(YearMonth month, double value) {
}
