package com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Statistiques du ratio sur tout l'historique (4 décimales)")
public record StatisticsResponse(
        @Schema(description = "Moyenne", example = "0.0076") double mean,
        @Schema(description = "Écart-type échantillon (n−1)", example = "0.0481") double stdDev,
        @Schema(description = "Nombre de points", example = "346") int count
) {
}
