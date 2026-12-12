package com.cairedine.finance.app.macro.margindebt.domain.model;

/**
 * Dernier point de la série, avec les paramètres du calcul.
 */
public record LatestMarginDebt(AdjustmentMode mode, double threshold, MarginDebtPoint point) {
}
