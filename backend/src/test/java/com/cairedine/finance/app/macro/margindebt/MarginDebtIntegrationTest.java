package com.cairedine.finance.app.macro.margindebt;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.skyscreamer.jsonassert.Customization;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.skyscreamer.jsonassert.comparator.CustomComparator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.temporaryRedirect;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Scénario complet, contexte Spring réel ; seules les sources HTTP sont simulées.
 * Les JSON attendus viennent de {@code integration/compute_expected.py}, jamais du code testé.
 * Les étapes partagent le stockage en mémoire : leur ordre compte.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MarginDebtIntegrationTest {

    private static final String BASE = "/api/v1/margin-debt";
    private static final String FRED_KEY = "cle-fred-integration-9f31c7";
    private static final String FRED_PATH = "/fred/series/observations";

    @RegisterExtension
    static final WireMockExtension SOURCES = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort()).resetOnEachTest(false).build();

    /** Toutes les réponses reçues, relues par la dernière étape. */
    private static final List<String> RESPONSES = new ArrayList<>();

    /** Sorties de chaque étape : l'extension de capture les oublie à la fin de chaque méthode. */
    private static final StringBuilder LOGS = new StringBuilder();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @DynamicPropertySource
    static void sources(DynamicPropertyRegistry registry) {
        registry.add("margin-debt.finra-url", () -> SOURCES.url("/finra/margin-statistics.xlsx"));
        registry.add("margin-debt.fred-base-url", SOURCES::baseUrl);
        registry.add("margin-debt.fred-api-key", () -> FRED_KEY);
        registry.add("margin-debt.shiller-url", () -> SOURCES.url("/shiller/data.csv"));
    }

    @AfterEach
    void keepLogs(CapturedOutput output) {
        LOGS.append(output.getAll());
    }

    @Test
    @Order(1)
    @DisplayName("1. Avant toute collecte : 409 DATA_NOT_COLLECTED")
    void seriesBeforeCollectIsConflict() throws Exception {
        MockHttpServletResponse response = call(get(BASE + "/series"));

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        assertThat(new JSONObject(body(response)).getString("code")).isEqualTo("DATA_NOT_COLLECTED");
    }

    @Test
    @Order(2)
    @DisplayName("2. Collecte des quatre sources")
    void collectsAllSources() throws Exception {
        stub("/finra/margin-statistics.xlsx", "finra-margin-statistics.xlsx");
        stubFred("SP500", "fred-sp500.json");
        stubFred("CPIAUCSL", "fred-cpiaucsl.json");
        // Comme datahub.io, qui redirige vers son hébergement de fichiers
        SOURCES.stubFor(WireMock.get("/shiller/data.csv")
                .willReturn(temporaryRedirect("/shiller/raw/data.csv")));
        stub("/shiller/raw/data.csv", "shiller-sp500.csv");

        JSONObject report = collect();

        JSONAssert.assertEquals("""
                [{"name": "FINRA", "status": "OK", "months": 40, "firstMonth": "2023-01", "lastMonth": "2026-04", "error": null},
                 {"name": "FRED_SP500", "status": "OK", "months": 40, "firstMonth": "2023-01", "lastMonth": "2026-04", "error": null},
                 {"name": "FRED_CPI", "status": "OK", "months": 39, "firstMonth": "2023-01", "lastMonth": "2026-04", "error": null},
                 {"name": "SHILLER_SP500", "status": "OK", "months": 3, "firstMonth": "2016-09", "lastMonth": "2016-11", "error": null}]""",
                report.getJSONArray("sources").toString(), JSONCompareMode.STRICT);
    }

    @Test
    @Order(3)
    @DisplayName("3. Série réelle conforme au calcul indépendant")
    void realSeriesMatchesExpected() throws Exception {
        String expected = resource("expected-series-real.json");
        assertThat(expected).contains("\"cpiEstimated\": true");

        assertSeries(expected, ok(get(BASE + "/series").param("mode", "real").param("threshold", "0.65")));
    }

    @Test
    @Order(4)
    @DisplayName("4. Série nominale conforme au calcul indépendant")
    void nominalSeriesMatchesExpected() throws Exception {
        assertSeries(resource("expected-series-nominal.json"), ok(get(BASE + "/series").param("mode", "nominal")));
    }

    @Test
    @Order(5)
    @DisplayName("5. Dernier point conforme au calcul indépendant")
    void latestMatchesExpected() throws Exception {
        JSONAssert.assertEquals(resource("expected-latest-real.json"),
                ok(get(BASE + "/latest").param("mode", "real").param("threshold", "0.65")), JSONCompareMode.STRICT);
    }

    @Test
    @Order(6)
    @DisplayName("6. Seuil sous le dernier z : dcaPaused passe à true, le reste ne change pas")
    void lowerThresholdOnlyChangesDcaPaused() throws Exception {
        JSONObject expectedLatest = new JSONObject(resource("expected-latest-real.json"));
        assertThat(expectedLatest.getBoolean("dcaPaused")).isFalse();
        double threshold = expectedLatest.getDouble("zScore") - 0.1;
        expectedLatest.put("threshold", threshold).put("dcaPaused", true);

        JSONAssert.assertEquals(expectedLatest.toString(),
                ok(get(BASE + "/latest").param("threshold", String.valueOf(threshold))), JSONCompareMode.STRICT);

        JSONObject expectedSeries = new JSONObject(resource("expected-series-real.json"));
        expectedSeries.put("threshold", threshold);
        for (int i = 0; i < expectedSeries.getJSONArray("points").length(); i++) {
            JSONObject point = expectedSeries.getJSONArray("points").getJSONObject(i);
            point.put("dcaPaused", point.getDouble("zScore") > threshold);
        }
        assertSeries(expectedSeries.toString(), ok(get(BASE + "/series").param("threshold", String.valueOf(threshold))));
    }

    @Test
    @Order(7)
    @DisplayName("7. FRED en panne : les autres sources sont collectées, la série ne change pas")
    void fredFailureKeepsPreviousData() throws Exception {
        SOURCES.stubFor(WireMock.get(urlPathEqualTo(FRED_PATH))
                .willReturn(serverError().withBody("Internal error for api_key=" + FRED_KEY)));

        JSONObject report = collect();

        JSONAssert.assertEquals("""
                [{"name": "FINRA", "status": "OK", "months": 40},
                 {"name": "FRED_SP500", "status": "ERROR", "months": 0, "firstMonth": null, "lastMonth": null, "error": "Réponse HTTP 500"},
                 {"name": "FRED_CPI", "status": "ERROR", "months": 0, "firstMonth": null, "lastMonth": null, "error": "Réponse HTTP 500"},
                 {"name": "SHILLER_SP500", "status": "OK", "months": 3}]""",
                report.getJSONArray("sources").toString(), JSONCompareMode.STRICT_ORDER);
        assertSeries(resource("expected-series-real.json"), ok(get(BASE + "/series").param("mode", "real").param("threshold", "0.65")));
    }

    @Test
    @Order(8)
    @DisplayName("8. La clé FRED est envoyée à FRED, jamais dans les réponses ni les logs")
    void fredKeyIsNeverExposed() {
        for (String series : List.of("SP500", "CPIAUCSL")) {
            SOURCES.verify(2, getRequestedFor(urlPathEqualTo(FRED_PATH))
                    .withQueryParam("series_id", equalTo(series)).withQueryParam("api_key", equalTo(FRED_KEY)));
        }
        assertThat(RESPONSES).hasSizeGreaterThanOrEqualTo(9).noneMatch(response -> response.contains(FRED_KEY));
        // Les sorties couvrent bien les étapes précédentes : l'échec de FRED y est journalisé.
        assertThat(LOGS.toString()).contains("source FRED_SP500").doesNotContain(FRED_KEY);
    }

    private JSONObject collect() throws Exception {
        JSONObject report = new JSONObject(ok(post(BASE + "/collect")));
        assertRecentInstant(report.getString("collectedAt"));
        return report;
    }

    /** Comparaison stricte, sauf collectedAt qui est vérifié à part. */
    private static void assertSeries(String expected, String actual) throws Exception {
        JSONAssert.assertEquals(expected, actual, new CustomComparator(JSONCompareMode.STRICT,
                new Customization("collectedAt", (first, second) -> true)));
        assertRecentInstant(new JSONObject(actual).getString("collectedAt"));
    }

    private static void assertRecentInstant(String iso) {
        assertThat(iso).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");
        assertThat(Instant.parse(iso)).isCloseTo(Instant.now(), within(Duration.ofMinutes(5)));
    }

    private String ok(MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse response = call(request);
        assertThat(response.getStatus()).as(body(response)).isEqualTo(200);
        return body(response);
    }

    private MockHttpServletResponse call(MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(request.with(jwt())).andReturn().getResponse();
        RESPONSES.add(body(response));
        return response;
    }

    private static String body(MockHttpServletResponse response) throws IOException {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static void stub(String path, String fixture) throws IOException {
        SOURCES.stubFor(WireMock.get(path)
                .willReturn(aResponse().withBody(bytes(fixture))));
    }

    private static void stubFred(String series, String fixture) throws IOException {
        SOURCES.stubFor(WireMock.get(urlPathEqualTo(FRED_PATH))
                .withQueryParam("series_id", equalTo(series))
                .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody(bytes(fixture))));
    }

    private static String resource(String fixture) throws IOException {
        return new String(bytes(fixture), StandardCharsets.UTF_8);
    }

    private static byte[] bytes(String fixture) throws IOException {
        return new ClassPathResource("integration/" + fixture).getContentAsByteArray();
    }
}
