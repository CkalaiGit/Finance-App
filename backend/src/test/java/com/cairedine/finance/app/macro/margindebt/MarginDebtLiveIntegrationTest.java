package com.cairedine.finance.app.macro.margindebt;

import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Vrais appels vers FINRA, FRED et datahub.io : {@code FRED_API_KEY=... ./mvnw verify -Plive}.
 * Ignoré sans clé ; échoue si la clé est présente et qu'une source est injoignable.
 * Les réponses sont écrites dans {@code target/live-snapshots/}.
 */
@Tag("live")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class MarginDebtLiveIntegrationTest {

    private static final Logger log = LoggerFactory.getLogger(MarginDebtLiveIntegrationTest.class);
    private static final String BASE = "/api/v1/margin-debt";
    private static final Path SNAPSHOTS = Path.of("target", "live-snapshots");
    private static final double THRESHOLD = 0.65;
    private static final double BENCHMARK_TOLERANCE = 0.15;

    /** Les z-scores de l'API sont arrondis : au plus près d'une borne, le statut dépend de la valeur non arrondie. */
    private static final double ROUNDING = 0.005 + 1e-9;

    /** Repères fournis par le cahier des charges : z réel attendu par mois. */
    private static final Map<String, Double> BENCHMARKS = new TreeMap<>(Map.of(
            "2000-03", 1.68, "2007-07", 1.95, "2009-03", -4.11, "2026-06", 1.36, "2026-09", 0.69, "2026-10", 0.44));

    private final JsonMapper json = JsonMapper.builder().build();
    private final List<String> responses = new ArrayList<>();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeAll
    static void requireFredKey() {
        String key =  "fbd1933ccb5ba64009ed69b336fb64e3";

        assumeTrue(key != null && !key.isBlank(),
                "Test live ignoré : variable d'environnement FRED_API_KEY absente (FRED_API_KEY=... ./mvnw verify -Plive)");
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    @DisplayName("Collecte réelle, série réelle et nominale, dernier point, confidentialité de la clé")
    void collectsAndComputesOnRealData(CapturedOutput output) throws Exception {
        verifyCollect(call("collect", post(BASE + "/collect")));

        JsonNode real = call("series-real", get(BASE + "/series").param("mode", "real").param("threshold", "0.65"));
        JsonNode nominal = call("series-nominal", get(BASE + "/series").param("mode", "nominal"));
        JsonNode latest = call("latest-real", get(BASE + "/latest").param("mode", "real"));
        logSummary(real);

        // Assertions groupées : un repère qui s'écarte n'en masque pas un autre.
        SoftAssertions softly = new SoftAssertions();
        verifyContract(softly, real);
        verifyStatistics(softly, real);
        verifyEstimatedCpi(softly, real);
        verifyBenchmarks(softly, real);

        softly.assertThat(zScores(nominal)).as("z-scores nominaux").isNotEqualTo(zScores(real));
        JsonNode last = points(real).getLast();
        for (String field : List.of("month", "zScore", "status", "statusLabel", "dcaPaused", "cpiEstimated")) {
            softly.assertThat(latest.get(field)).as("/latest." + field).isEqualTo(last.get(field));
        }

        String key = System.getenv("FRED_API_KEY");
        softly.assertThat(responses.stream().anyMatch(body -> body.contains(key))).as("clé FRED dans une réponse").isFalse();
        softly.assertThat(output.getAll().contains(key)).as("clé FRED dans les logs").isFalse();
        softly.assertAll();
    }

    private static void verifyCollect(JsonNode report) {
        Map<String, JsonNode> sources = new LinkedHashMap<>();
        report.get("sources").forEach(source -> sources.put(source.get("name").asString(), source));
        assertThat(sources).containsOnlyKeys("FINRA", "FRED_SP500", "FRED_CPI", "SHILLER_SP500");
        assertThat(sources.values()).allSatisfy(source -> assertThat(source.get("status").asString())
                .as(source.toString()).isEqualTo("OK"));

        YearMonth now = YearMonth.now(ZoneOffset.UTC);
        assertThat(sources.get("FINRA").get("firstMonth").asString()).isEqualTo("1997-01");
        assertThat(sources.get("FINRA").get("lastMonth").asString())
                .isIn(now.minusMonths(1).toString(), now.minusMonths(2).toString());
        assertThat(sources.get("FRED_SP500").get("months").asInt()).isGreaterThanOrEqualTo(110);
        assertThat(sources.get("FRED_CPI").get("firstMonth").asString()).isLessThanOrEqualTo("1997-01");
        assertThat(sources.get("SHILLER_SP500").get("firstMonth").asString()).isLessThanOrEqualTo("1997-01");
        assertThat(sources.get("SHILLER_SP500").get("lastMonth").asString()).isEqualTo("2016-11");
    }

    private static void verifyContract(SoftAssertions softly, JsonNode series) {
        softly.assertThat(series.propertyNames()).containsExactlyInAnyOrder(
                "mode", "threshold", "statistics", "points", "sources", "collectedAt");
        softly.assertThat(series.get("mode").asString()).isEqualTo("real");
        softly.assertThat(series.get("threshold").asDouble()).isEqualTo(THRESHOLD);
        softly.assertThat(series.get("statistics").propertyNames()).containsExactlyInAnyOrder("mean", "stdDev", "count");
        softly.assertThat(series.get("sources").propertyNames()).containsExactlyInAnyOrder("debt", "market", "cpi");

        List<JsonNode> points = points(series);
        softly.assertThat(points.getFirst().get("month").asString()).isEqualTo("1998-01");
        softly.assertThat(series.get("statistics").get("count").asInt()).isEqualTo(points.size());

        YearMonth expectedMonth = YearMonth.of(1998, 1);
        for (JsonNode point : points) {
            String month = point.get("month").asString();
            softly.assertThat(month).as("mois croissants sans trou").isEqualTo(expectedMonth.toString());
            expectedMonth = YearMonth.parse(month).plusMonths(1);
            softly.assertThat(point.propertyNames()).as(month).containsExactlyInAnyOrder("month", "debtBillions", "marketIndex",
                    "cpi", "cpiEstimated", "ratioPct", "zScore", "status", "statusLabel", "dcaPaused");
            for (String field : List.of("debtBillions", "marketIndex", "cpi", "ratioPct", "zScore")) {
                softly.assertThat(point.get(field).isNumber()).as(month + " " + field + " numérique").isTrue();
            }
            for (String field : List.of("status", "statusLabel")) {
                softly.assertThat(point.get(field).isString()).as(month + " " + field + " texte").isTrue();
            }
            for (String field : List.of("cpiEstimated", "dcaPaused")) {
                softly.assertThat(point.get(field).isBoolean()).as(month + " " + field + " booléen").isTrue();
            }
            verifyStatus(softly, point);
        }
    }

    private static void verifyStatus(SoftAssertions softly, JsonNode point) {
        double z = point.get("zScore").asDouble();
        softly.assertThat(point.get("status").asString()).as(point.toString()).isIn(status(z - ROUNDING), status(z + ROUNDING));
        if (Math.abs(z - THRESHOLD) > ROUNDING) {
            softly.assertThat(point.get("dcaPaused").asBoolean()).as(point.toString()).isEqualTo(z > THRESHOLD);
        }
    }

    /** Réécrit ici plutôt que repris du domaine : le test ne doit pas hériter d'une erreur du code testé. */
    private static String status(double z) {
        if (z >= 2) {
            return "TRES_OPTIMISTE";
        }
        if (z >= 1) {
            return "OPTIMISTE";
        }
        if (z > -1) {
            return "NEUTRE";
        }
        return z > -2 ? "PESSIMISTE" : "TRES_PESSIMISTE";
    }

    private static void verifyStatistics(SoftAssertions softly, JsonNode series) {
        double[] z = zScores(series).values().stream().mapToDouble(Double::doubleValue).toArray();
        double mean = Arrays.stream(z).average().orElseThrow();
        double variance = Arrays.stream(z).map(value -> (value - mean) * (value - mean)).sum() / (z.length - 1);
        softly.assertThat(mean).as("moyenne des z").isCloseTo(0, within(0.01));
        softly.assertThat(Math.sqrt(variance)).as("écart-type des z").isCloseTo(1, within(0.01));
    }

    private static void verifyEstimatedCpi(SoftAssertions softly, JsonNode series) {
        Set<String> estimated = new TreeSet<>();
        points(series).stream().filter(point -> point.get("cpiEstimated").asBoolean())
                .forEach(point -> estimated.add(point.get("month").asString()));
        softly.assertThat(estimated).as("mois dépendant du CPI d'octobre 2025").containsExactly("2025-10", "2026-10");
    }

    private static void verifyBenchmarks(SoftAssertions softly, JsonNode series) {
        JsonNode june = points(series).stream()
                .filter(point -> point.get("month").asString().equals("2026-06")).findFirst().orElseThrow();
        softly.assertThat(june.get("debtBillions").asDouble()).as("dette 2026-06").isBetween(1495.0, 1510.0);

        Map<String, Double> z = zScores(series);
        BENCHMARKS.forEach((month, expected) -> softly.assertThat(z.get(month)).as("z réel " + month)
                .isCloseTo(expected, within(BENCHMARK_TOLERANCE)));
        softly.assertThat(z.get("2007-07")).as("z(2007-07) > z(2000-03)").isGreaterThan(z.get("2000-03"));
        softly.assertThat(z.get("2000-03")).as("z(2000-03) > z(2026-06)").isGreaterThan(z.get("2026-06"));
        softly.assertThat(z.get("2026-06")).as("z(2026-06) > 1").isGreaterThan(1);
        String lowest = z.entrySet().stream().min(Map.Entry.comparingByValue()).orElseThrow().getKey();
        softly.assertThat(lowest).as("mois du z minimal").isEqualTo("2009-03");
    }

    private static void logSummary(JsonNode series) {
        JsonNode last = points(series).getLast();
        log.info("Live : dernier mois {}, z = {}", last.get("month").asString(), last.get("zScore").asDouble());
        Map<String, Double> z = zScores(series);
        BENCHMARKS.forEach((month, expected) -> {
            Double actual = z.get(month);
            log.info("Live : repère {} attendu {}, obtenu {}, écart {}", month, expected, actual,
                    actual == null ? "-" : "%+.2f".formatted(actual - expected));
        });
    }

    private static List<JsonNode> points(JsonNode series) {
        return StreamSupport.stream(series.get("points").spliterator(), false).toList();
    }

    private static Map<String, Double> zScores(JsonNode series) {
        Map<String, Double> scores = new LinkedHashMap<>();
        points(series).forEach(point -> scores.put(point.get("month").asString(), point.get("zScore").asDouble()));
        return scores;
    }

    private JsonNode call(String snapshot, MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(request.with(jwt())).andReturn().getResponse();
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        responses.add(body);
        Files.createDirectories(SNAPSHOTS);
        JsonNode content = json.readTree(body);
        Files.writeString(SNAPSHOTS.resolve(snapshot + ".json"),
                json.writerWithDefaultPrettyPrinter().writeValueAsString(content));
        assertThat(response.getStatus()).as(body).isEqualTo(200);
        return content;
    }
}
