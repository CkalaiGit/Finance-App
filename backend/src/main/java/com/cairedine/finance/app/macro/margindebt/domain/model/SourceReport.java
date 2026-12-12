package com.cairedine.finance.app.macro.margindebt.domain.model;

import java.time.YearMonth;

/**
 * Résultat de la collecte d'une source. En échec, months vaut 0 et les bornes sont null,
 * même si des données d'une collecte précédente sont conservées.
 */
public record SourceReport(
        DataSource source,
        Status status,
        int months,
        YearMonth firstMonth,
        YearMonth lastMonth,
        String error
) {

    public enum Status {
        OK,
        ERROR
    }

    public static SourceReport ok(DataSource source, int months, YearMonth firstMonth, YearMonth lastMonth) {
        return new SourceReport(source, Status.OK, months, firstMonth, lastMonth, null);
    }

    public static SourceReport error(DataSource source, String error) {
        return new SourceReport(source, Status.ERROR, 0, null, null, error);
    }
}
