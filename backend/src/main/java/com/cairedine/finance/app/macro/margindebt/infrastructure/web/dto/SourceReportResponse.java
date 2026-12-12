package com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Résultat de la collecte d'une source")
public record SourceReportResponse(
        @Schema(description = "Source", allowableValues = {"FINRA", "FRED_SP500", "FRED_CPI", "SHILLER_SP500"}) String name,
        @Schema(description = "Statut", allowableValues = {"OK", "ERROR"}) String status,
        @Schema(description = "Nombre de mois collectés, 0 en cas d'erreur", example = "358") int months,
        @Schema(description = "Premier mois (AAAA-MM), null en cas d'erreur", example = "1997-01", nullable = true) String firstMonth,
        @Schema(description = "Dernier mois (AAAA-MM), null en cas d'erreur", example = "2026-10", nullable = true) String lastMonth,
        @Schema(description = "Cause de l'échec, null si la source est collectée", nullable = true) String error
) {
}
