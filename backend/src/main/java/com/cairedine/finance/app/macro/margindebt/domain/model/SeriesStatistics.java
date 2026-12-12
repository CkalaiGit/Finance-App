package com.cairedine.finance.app.macro.margindebt.domain.model;

/**
 * Statistiques du ratio sur tout l'historique calculable (écart-type échantillon, n−1).
 */
public record SeriesStatistics(double mean, double stdDev, int count) {
}
