package com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "Rapport de collecte de la dette sur marge")
public record CollectReportResponse(
        @Schema(description = "Date de la collecte", example = "2026-12-12T15:00:00Z") Instant collectedAt,
        @Schema(description = "Résultat par source") List<SourceReportResponse> sources
) {
}
