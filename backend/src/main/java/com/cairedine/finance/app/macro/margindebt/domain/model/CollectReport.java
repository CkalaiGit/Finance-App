package com.cairedine.finance.app.macro.margindebt.domain.model;

import java.time.Instant;
import java.util.List;

/**
 * Rapport d'une collecte, une entrée par source.
 */
public record CollectReport(Instant collectedAt, List<SourceReport> sources) {

    public CollectReport {
        sources = List.copyOf(sources);
    }
}
