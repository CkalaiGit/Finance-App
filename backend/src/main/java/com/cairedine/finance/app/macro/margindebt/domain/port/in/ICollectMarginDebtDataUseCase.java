package com.cairedine.finance.app.macro.margindebt.domain.port.in;

import com.cairedine.finance.app.macro.margindebt.domain.model.CollectReport;

/**
 * Télécharge toutes les sources et conserve ce qui a pu l'être.
 */
public interface ICollectMarginDebtDataUseCase {

    /**
     * Ne lève pas d'exception pour une source en échec : l'erreur figure dans le rapport.
     */
    CollectReport collect();
}
