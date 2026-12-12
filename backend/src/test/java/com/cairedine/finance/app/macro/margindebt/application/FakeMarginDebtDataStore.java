package com.cairedine.finance.app.macro.margindebt.application;

import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtData;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IMarginDebtDataStorePort;

import java.util.Optional;

class FakeMarginDebtDataStore implements IMarginDebtDataStorePort {

    private MarginDebtData data;

    @Override
    public Optional<MarginDebtData> load() {
        return Optional.ofNullable(data);
    }

    @Override
    public void save(MarginDebtData data) {
        this.data = data;
    }
}
