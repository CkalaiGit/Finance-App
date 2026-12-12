package com.cairedine.finance.app.macro.margindebt.domain.port.out;

import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtData;

import java.util.Optional;

/**
 * Conservation des données collectées.
 */
public interface IMarginDebtDataStorePort {

    Optional<MarginDebtData> load();

    void save(MarginDebtData data);
}
