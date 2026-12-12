package com.cairedine.finance.app.macro.margindebt.domain.model;

import com.cairedine.finance.app.shared.exceptions.InvalidQueryParameterException;

import java.time.YearMonth;

/**
 * Paramètres de consultation, validés à la construction.
 *
 * @param from premier mois restitué (inclus), null = depuis le début
 * @param to   dernier mois restitué (inclus), null = jusqu'à la fin
 */
public record MarginDebtQuery(AdjustmentMode mode, double threshold, YearMonth from, YearMonth to) {

    public static final double DEFAULT_THRESHOLD = 0.65;
    public static final double MIN_THRESHOLD = -10;
    public static final double MAX_THRESHOLD = 10;

    public MarginDebtQuery {
        if (!(threshold >= MIN_THRESHOLD && threshold <= MAX_THRESHOLD)) {
            throw new InvalidQueryParameterException("threshold doit être compris entre -10 et 10");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidQueryParameterException("from doit être antérieur ou égal à to");
        }
    }
}
