package com.cairedine.finance.app.macro.margindebt.domain.model;

/**
 * CPI d'un mois, publié ou interpolé.
 */
public record CpiValue(double value, boolean estimated) {
}
