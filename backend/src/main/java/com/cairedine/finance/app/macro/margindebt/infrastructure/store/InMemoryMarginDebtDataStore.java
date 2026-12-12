package com.cairedine.finance.app.macro.margindebt.infrastructure.store;

import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtData;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IMarginDebtDataStorePort;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stockage en mémoire uniquement : les conditions d'utilisation de FRED interdisent de conserver ses données en base.
 * Vide après un redémarrage.
 */
@Component
class InMemoryMarginDebtDataStore implements IMarginDebtDataStorePort {

    private final AtomicReference<MarginDebtData> current = new AtomicReference<>();

    @Override
    public Optional<MarginDebtData> load() {
        return Optional.ofNullable(current.get());
    }

    @Override
    public void save(MarginDebtData data) {
        current.set(data);
    }
}
