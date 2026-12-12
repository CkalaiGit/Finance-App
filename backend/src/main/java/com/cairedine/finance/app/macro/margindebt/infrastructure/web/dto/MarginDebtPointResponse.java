package com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Point mensuel de la courbe")
public record MarginDebtPointResponse(
        @Schema(description = "Mois (AAAA-MM)", example = "2026-10") String month,
        @Schema(description = "Dette sur marge FINRA, en milliards de dollars", example = "1448.4") double debtBillions,
        @Schema(description = "S&P 500", example = "7580.07") double marketIndex,
        @Schema(description = "CPI-U (CPIAUCSL) ; null si inconnu, en mode nominal seulement", example = "337.476", nullable = true) Double cpi,
        @Schema(description = "Vrai si le calcul utilise un CPI interpolé, en t ou en t−12") boolean cpiEstimated,
        @Schema(description = "Variation annuelle de la dette rapportée à l'indice, en %", example = "2.88") double ratioPct,
        @Schema(description = "z-score du ratio", example = "0.44") double zScore,
        @Schema(description = "Statut", allowableValues = {"TRES_OPTIMISTE", "OPTIMISTE", "NEUTRE", "PESSIMISTE", "TRES_PESSIMISTE"}) String status,
        @Schema(description = "Libellé du statut", example = "Neutre") String statusLabel,
        @Schema(description = "Vrai si le z-score, avant arrondi, est strictement supérieur au seuil") boolean dcaPaused
) {
}
