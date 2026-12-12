package com.cairedine.finance.app.macro.margindebt.infrastructure.web;

import com.cairedine.finance.app.macro.margindebt.domain.model.CollectReport;
import com.cairedine.finance.app.macro.margindebt.domain.model.DataSource;
import com.cairedine.finance.app.macro.margindebt.domain.model.LatestMarginDebt;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtPoint;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtQuery;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtSeries;
import com.cairedine.finance.app.macro.margindebt.domain.model.Sentiment;
import com.cairedine.finance.app.macro.margindebt.domain.model.SeriesStatistics;
import com.cairedine.finance.app.macro.margindebt.domain.model.SourceReport;
import com.cairedine.finance.app.macro.margindebt.domain.port.in.ICollectMarginDebtDataUseCase;
import com.cairedine.finance.app.macro.margindebt.domain.port.in.IGetMarginDebtSeriesUseCase;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.mapper.MarginDebtQueryMapper;
import com.cairedine.finance.app.macro.margindebt.infrastructure.web.mapper.MarginDebtWebMapper;
import com.cairedine.finance.app.shared.exceptions.DataNotCollectedException;
import com.cairedine.finance.app.shared.exceptions.InsufficientHistoryException;
import com.cairedine.finance.app.shared.exceptions.ZeroStandardDeviationException;
import com.cairedine.finance.app.user.domain.service.IUserSyncService;
import com.cairedine.finance.app.user.infrastructure.security.SecurityConfig;
import com.cairedine.finance.app.user.infrastructure.security.WebConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MarginDebtController.class)
@Import({MarginDebtWebMapper.class, MarginDebtQueryMapper.class, SecurityConfig.class, WebConfig.class})
class MarginDebtControllerTest {

    private static final String BASE = "/api/v1/margin-debt";
    private static final Instant COLLECTED_AT = Instant.parse("2026-12-12T15:00:00Z");
    private static final YearMonth OCTOBER = YearMonth.of(2026, 10);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ICollectMarginDebtDataUseCase collectUseCase;

    @MockitoBean
    private IGetMarginDebtSeriesUseCase seriesUseCase;

    @MockitoBean
    private IUserSyncService userSyncService;

    /** Le cas d'usage simulé applique la requête reçue : seuil, mode et période viennent bien du contrôleur. */
    @BeforeEach
    void setUp() {
        when(seriesUseCase.getSeries(any())).thenAnswer(call -> series(call.getArgument(0)));
        when(seriesUseCase.getLatest(any())).thenAnswer(call -> {
            MarginDebtQuery query = call.getArgument(0);
            return new LatestMarginDebt(query.mode(), query.threshold(), series(query).points().getLast());
        });
    }

    @Test
    @DisplayName("GET /series : objet à la racine, champs du contrat, arrondis, mois croissants")
    void seriesMatchesContract() throws Exception {
        mockMvc.perform(get(BASE + "/series").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "mode": "real",
                          "threshold": 0.65,
                          "statistics": {"mean": 0.0076, "stdDev": 0.0481, "count": 345},
                          "points": [
                            {"month": "2026-08", "debtBillions": 1453.8, "marketIndex": 7686.14, "cpi": 334.131, "cpiEstimated": false,
                             "ratioPct": 4.67, "zScore": 0.81, "status": "NEUTRE", "statusLabel": "Neutre", "dcaPaused": true},
                            {"month": "2026-09", "debtBillions": 1480.1, "marketIndex": 7651.54, "cpi": 336.298, "cpiEstimated": false,
                             "ratioPct": -10.01, "zScore": -2.35, "status": "TRES_PESSIMISTE", "statusLabel": "Très pessimiste", "dcaPaused": false},
                            {"month": "2026-10", "debtBillions": 1448.4, "marketIndex": 7580.07, "cpi": 337.476, "cpiEstimated": true,
                             "ratioPct": 2.88, "zScore": 0.44, "status": "NEUTRE", "statusLabel": "Neutre", "dcaPaused": false}
                          ],
                          "sources": {"debt": "FINRA", "market": "S&P 500 (Shiller avant 2016-12, FRED ensuite)", "cpi": "FRED CPIAUCSL"},
                          "collectedAt": "2026-12-12T15:00:00Z"
                        }""", JsonCompareMode.STRICT))
                .andExpect(jsonPath("$.statistics.count").value(345))
                .andExpect(jsonPath("$.points[0].dcaPaused").value(true))
                .andExpect(jsonPath("$.points[0].zScore").value(0.81))
                .andExpect(jsonPath("$[0]").doesNotExist());
    }

    @ParameterizedTest(name = "z = 0,44 et threshold = {0} → dcaPaused = {1}")
    @CsvSource({"0.65, false", "0.30, true"})
    void dcaPausedFollowsThreshold(double threshold, boolean paused) throws Exception {
        mockMvc.perform(get(BASE + "/series").param("threshold", String.valueOf(threshold)).param("from", "2026-10").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.threshold").value(threshold))
                .andExpect(jsonPath("$.points[0].month").value("2026-10"))
                .andExpect(jsonPath("$.points[0].zScore").value(0.44))
                .andExpect(jsonPath("$.points[0].dcaPaused").value(paused));
        mockMvc.perform(get(BASE + "/latest").param("threshold", String.valueOf(threshold)).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.threshold").value(threshold))
                .andExpect(jsonPath("$.zScore").value(0.44))
                .andExpect(jsonPath("$.dcaPaused").value(paused));
    }

    @Test
    void seriesIsFilteredByPeriod() throws Exception {
        mockMvc.perform(get(BASE + "/series").param("from", "2026-08").param("to", "2026-09").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points[*].month", contains("2026-08", "2026-09")))
                .andExpect(jsonPath("$.statistics.count").value(345));
        mockMvc.perform(get(BASE + "/series").param("to", "2000-01").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points", hasSize(0)));
    }

    @Test
    void latestMatchesContract() throws Exception {
        mockMvc.perform(get(BASE + "/latest").param("mode", "nominal").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"month": "2026-10", "zScore": 0.44, "status": "NEUTRE", "statusLabel": "Neutre", "dcaPaused": false,
                         "threshold": 0.65, "mode": "nominal", "cpiEstimated": true}""",
                        JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("POST /collect : 200 même avec une source en erreur, champs null présents")
    void collectReportsEachSource() throws Exception {
        when(collectUseCase.collect()).thenReturn(new CollectReport(COLLECTED_AT, List.of(
                SourceReport.ok(DataSource.FINRA, 358, YearMonth.of(1997, 1), OCTOBER),
                SourceReport.error(DataSource.SHILLER_SP500, "Timeout après 30 s"))));

        mockMvc.perform(post(BASE + "/collect").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"collectedAt": "2026-12-12T15:00:00Z",
                         "sources": [
                           {"name": "FINRA", "status": "OK", "months": 358, "firstMonth": "1997-01", "lastMonth": "2026-10", "error": null},
                           {"name": "SHILLER_SP500", "status": "ERROR", "months": 0, "firstMonth": null, "lastMonth": null, "error": "Timeout après 30 s"}
                         ]}""", JsonCompareMode.STRICT))
                .andExpect(jsonPath("$.sources[1].firstMonth").value(nullValue()));
    }

    @ParameterizedTest(name = "{0}={1}")
    @CsvSource({
            "mode, brut", "mode, REAL",
            "threshold, 10.01", "threshold, -10.01", "threshold, abc", "threshold, NaN",
            "from, 2026-13", "from, 2026-1", "to, 2026-10-01", "to, hier"
    })
    void invalidParameterIsBadRequest(String name, String value) throws Exception {
        mockMvc.perform(get(BASE + "/series").param(name, value).with(jwt()))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(jsonPath("$.code").value("INVALID_QUERY_PARAMETER"));
    }

    @Test
    void reversedPeriodIsBadRequest() throws Exception {
        mockMvc.perform(get(BASE + "/series").param("from", "2026-10").param("to", "2026-09").with(jwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY_PARAMETER"));
    }

    static Stream<Arguments> businessErrors() {
        return Stream.of(
                Arguments.of(new DataNotCollectedException("appelez POST /api/v1/margin-debt/collect"), 409, "DATA_NOT_COLLECTED"),
                Arguments.of(new InsufficientHistoryException("12 points"), 422, "INSUFFICIENT_HISTORY"),
                Arguments.of(new ZeroStandardDeviationException("constant"), 422, "ZERO_STANDARD_DEVIATION"));
    }

    @ParameterizedTest(name = "{2}")
    @MethodSource("businessErrors")
    void businessErrorIsProblemDetail(RuntimeException error, int httpStatus, String code) throws Exception {
        doThrow(error).when(seriesUseCase).getSeries(any());
        doThrow(error).when(seriesUseCase).getLatest(any());

        for (String path : List.of("/series", "/latest")) {
            mockMvc.perform(get(BASE + path).with(jwt()))
                    .andExpect(status().is(httpStatus))
                    .andExpect(content().contentType("application/problem+json"))
                    .andExpect(jsonPath("$.code").value(code))
                    .andExpect(jsonPath("$.detail").value(error.getMessage()));
        }
    }

    private static MarginDebtSeries series(MarginDebtQuery query) {
        List<MarginDebtPoint> points = List.of(
                point(OCTOBER.minusMonths(2), 1453.832, 7686.14, 334.131, false, 0.046651, 0.8123, query),
                point(OCTOBER.minusMonths(1), 1480.054, 7651.54, 336.298, false, -0.10005, -2.345, query),
                point(OCTOBER, 1448.36, 7580.065, 337.4756, true, 0.02876, 0.4389, query));
        return new MarginDebtSeries(query.mode(), query.threshold(), new SeriesStatistics(0.00764, 0.04805, 345),
                points, COLLECTED_AT).between(query.from(), query.to());
    }

    private static MarginDebtPoint point(YearMonth month, double debt, double index, double cpi, boolean estimated,
                                         double ratio, double zScore, MarginDebtQuery query) {
        return new MarginDebtPoint(month, debt, index, cpi, estimated, ratio, zScore,
                Sentiment.fromZScore(zScore), zScore > query.threshold());
    }
}
