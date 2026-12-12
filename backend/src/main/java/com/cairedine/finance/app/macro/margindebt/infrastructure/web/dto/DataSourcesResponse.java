package com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Provenance des données")
public record DataSourcesResponse(
        @Schema(description = "Dette sur marge", example = "FINRA") String debt,
        @Schema(description = "Indice de marché") String market,
        @Schema(description = "Inflation", example = "FRED CPIAUCSL") String cpi
) {
}
