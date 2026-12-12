package com.cairedine.finance.app.macro.margindebt.domain.model;

import java.time.Instant;
import java.util.List;

/**
 * Données brutes collectées. Une source jamais collectée est une liste vide.
 *
 * @param collectedAt dernière collecte ayant mis à jour au moins une source
 */
public record MarginDebtData(
        List<MonthlyDebt> debts,
        List<MonthlyValue> fredSp500,
        List<MonthlyValue> shillerSp500,
        List<MonthlyValue> cpi,
        Instant collectedAt
) {

    public MarginDebtData {
        debts = List.copyOf(debts);
        fredSp500 = List.copyOf(fredSp500);
        shillerSp500 = List.copyOf(shillerSp500);
        cpi = List.copyOf(cpi);
    }
}
