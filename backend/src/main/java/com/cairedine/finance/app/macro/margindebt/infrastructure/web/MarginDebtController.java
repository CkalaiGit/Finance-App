package com.cairedine.finance.app.macro.margindebt.infrastructure.web;

import com.cairedine.finance.app.macro.margindebt.domain.port.in.ICollectMarginDebtDataUseCase;
import com.cairedine.finance.app.macro.margindebt.domain.port.in.IGetMarginDebtSeriesUseCase;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto.CollectReportResponse;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto.LatestMarginDebtResponse;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.dto.MarginDebtSeriesResponse;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.mapper.MarginDebtQueryMapper;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.mapper.MarginDebtWebMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/margin-debt")
@RequiredArgsConstructor
@Tag(name = "Dette sur marge", description = "Z-score de la dette sur marge FINRA (méthode Current Market Valuation)")
@ApiResponse(responseCode = "200", description = "Succès", useReturnTypeSchema = true)
@ApiResponse(responseCode = "401", description = "Non authentifié", content = @Content)
public class MarginDebtController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final ICollectMarginDebtDataUseCase collectUseCase;
    private final IGetMarginDebtSeriesUseCase seriesUseCase;
    private final MarginDebtQueryMapper queryMapper;
    private final MarginDebtWebMapper webMapper;

    @PostMapping("/collect")
    @Operation(summary = "Collecter les données FINRA, FRED et Shiller",
            description = "Une source en échec est signalée dans le rapport et garde ses données précédentes. "
                    + "Les données sont en mémoire : à relancer après un redémarrage.")
    public CollectReportResponse collect() {
        return webMapper.toResponse(collectUseCase.collect());
    }

    @GetMapping("/series")
    @Operation(summary = "Courbe du z-score",
            description = "from et to filtrent les points restitués, pas le calcul des statistiques.")
    @ApiResponse(responseCode = "400", description = "INVALID_QUERY_PARAMETER",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "DATA_NOT_COLLECTED",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "INSUFFICIENT_HISTORY ou ZERO_STANDARD_DEVIATION",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public MarginDebtSeriesResponse series(
            @Parameter(description = "Premier mois restitué, inclus (AAAA-MM)", example = "2020-01")
            @RequestParam(required = false) String from,
            @Parameter(description = "Dernier mois restitué, inclus (AAAA-MM)", example = "2026-10")
            @RequestParam(required = false) String to,
            @Parameter(description = "Mode de calcul", schema = @Schema(allowableValues = {"real", "nominal"}, defaultValue = "real"))
            @RequestParam(required = false) String mode,
            @Parameter(description = "Seuil de suspension du DCA, entre -10 et 10",
                    schema = @Schema(type = "number", minimum = "-10", maximum = "10", defaultValue = "0.65"))
            @RequestParam(required = false) String threshold) {
        return webMapper.toResponse(seriesUseCase.getSeries(queryMapper.toQuery(mode, threshold, from, to)));
    }

    @GetMapping("/latest")
    @Operation(summary = "Dernier point de la courbe")
    @ApiResponse(responseCode = "400", description = "INVALID_QUERY_PARAMETER",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "DATA_NOT_COLLECTED",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "INSUFFICIENT_HISTORY ou ZERO_STANDARD_DEVIATION",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public LatestMarginDebtResponse latest(
            @Parameter(description = "Mode de calcul", schema = @Schema(allowableValues = {"real", "nominal"}, defaultValue = "real"))
            @RequestParam(required = false) String mode,
            @Parameter(description = "Seuil de suspension du DCA, entre -10 et 10",
                    schema = @Schema(type = "number", minimum = "-10", maximum = "10", defaultValue = "0.65"))
            @RequestParam(required = false) String threshold) {
        return webMapper.toResponse(seriesUseCase.getLatest(queryMapper.toQuery(mode, threshold, null, null)));
    }
}
