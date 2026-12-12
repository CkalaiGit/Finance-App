package com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "Courbe du z-score de la dette sur marge")
public record MarginDebtSeriesResponse(
        @Schema(description = "Mode de calcul", allowableValues = {"real", "nominal"}) String mode,
        @Schema(description = "Seuil de suspension du DCA", example = "0.65") double threshold,
        @Schema(description = "Statistiques sur tout l'historique, indépendantes de from et to") StatisticsResponse statistics,
        @Schema(description = "Points triés par mois croissant") List<MarginDebtPointResponse> points,
        @Schema(description = "Provenance des données") DataSourcesResponse sources,
        @Schema(description = "Dernière collecte ayant abouti", example = "2026-12-12T15:00:00Z") Instant collectedAt
) {
}
