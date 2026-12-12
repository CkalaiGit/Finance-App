package com.cairedine.finance.app.macro.margindebt.domain.service;

import com.cairedine.finance.app.macro.margindebt.domain.model.CpiValue;
import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;

import java.time.YearMonth;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Comble un mois de CPI manquant entre deux mois publiés (octobre 2025 n'a pas été publié par le BLS),
 * par interpolation géométrique. Un trou de plusieurs mois n'est pas comblé.
 */
public final class CpiGapFiller {

    private CpiGapFiller() {
    }

    public static NavigableMap<YearMonth, CpiValue> fill(List<MonthlyValue> published) {
        NavigableMap<YearMonth, CpiValue> result = new TreeMap<>();
        published.forEach(cpi -> result.put(cpi.month(), new CpiValue(cpi.value(), false)));

        for (MonthlyValue previous : published) {
            YearMonth missing = previous.month().plusMonths(1);
            CpiValue next = result.get(missing.plusMonths(1));
            if (!result.containsKey(missing) && next != null && !next.estimated()) {
                result.put(missing, new CpiValue(Math.sqrt(previous.value() * next.value()), true));
            }
        }
        return result;
    }
}
