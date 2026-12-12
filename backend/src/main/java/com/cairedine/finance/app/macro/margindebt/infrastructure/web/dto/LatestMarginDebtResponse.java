package com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Dernier point de la courbe")
public record LatestMarginDebtResponse(
        @Schema(description = "Mois (AAAA-MM)", example = "2026-10") String month,
        @Schema(description = "z-score", example = "0.44") double zScore,
        @Schema(description = "Statut", example = "NEUTRE") String status,
        @Schema(description = "Libellé du statut", example = "Neutre") String statusLabel,
        @Schema(description = "Vrai si le z-score, avant arrondi, est strictement supérieur au seuil") boolean dcaPaused,
        @Schema(description = "Seuil de suspension du DCA", example = "0.65") double threshold,
        @Schema(description = "Mode de calcul", allowableValues = {"real", "nominal"}) String mode,
        @Schema(description = "Vrai si le calcul utilise un CPI interpolé") boolean cpiEstimated
) {
}
