package com.cairedine.finance.app.macro.margindebt.domain.model;

import java.time.YearMonth;

/**
 * Point de la courbe, sans arrondi.
 *
 * @param cpi          CPI du mois ; null si inconnu (possible en mode nominal seulement)
 * @param cpiEstimated vrai si le calcul du ratio utilise un CPI interpolé, en t ou en t−12
 * @param ratio        variation annuelle de la dette rapportée à l'indice de marché
 */
public record MarginDebtPoint(
        YearMonth month,
        double debtBillions,
        double marketIndex,
        Double cpi,
        boolean cpiEstimated,
        double ratio,
        double zScore,
        Sentiment sentiment,
        boolean dcaPaused
) {
}
