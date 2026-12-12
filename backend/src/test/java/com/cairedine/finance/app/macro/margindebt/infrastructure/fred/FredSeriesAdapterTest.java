package com.cairedine.finance.app.macro.margindebt.infrastructure.fred;

import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;
import com.cairedine.finance.app.macro.margindebt.infrastructure.TestProperties;
import com.cairedine.finance.app.shared.exceptions.ExternalSourceException;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class FredSeriesAdapterTest {

    private static final String KEY = TestProperties.FRED_KEY;
    private static final String URL = "https://fred.test/fred/series/observations";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    @Test
    @DisplayName("S&P 500 : agrégation mensuelle en fin de mois")
    void requestsEndOfMonthSp500() {
        server.expect(requestTo(startsWith(URL)))
                .andExpect(queryParam("series_id", "SP500"))
                .andExpect(queryParam("frequency", "m"))
                .andExpect(queryParam("aggregation_method", "eop"))
                .andExpect(queryParam("file_type", "json"))
                .andExpect(queryParam("api_key", KEY))
                .andRespond(json("""
                        {"count": 1, "observations": [{"realtime_start": "x", "date": "2026-10-01", "value": "7580.06"}]}"""));

        assertThat(adapter(KEY).fetchSp500EndOfMonth()).containsExactly(new MonthlyValue(YearMonth.of(2026, 10), 7580.06));
        server.verify();
    }

    @Test
    @DisplayName("CPI : un mois non publié (« . ») est absent du résultat")
    void skipsUnpublishedCpi() {
        server.expect(requestTo(startsWith(URL))).andExpect(queryParam("series_id", "CPIAUCSL"))
                .andRespond(json("""
                        {"observations": [{"date": "2025-09-01", "value": "324.245"},
                                          {"date": "2025-10-01", "value": "."},
                                          {"date": "2025-11-01", "value": "325.063"}]}"""));

        assertThat(adapter(KEY).fetchCpi()).containsExactly(
                new MonthlyValue(YearMonth.of(2025, 9), 324.245), new MonthlyValue(YearMonth.of(2025, 11), 325.063));
    }

    @Test
    @DisplayName("Erreur HTTP dont le corps cite la clé : le message ne la contient pas")
    void httpErrorDoesNotLeakKey() {
        server.expect(requestTo(startsWith(URL))).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .body("{\"error_message\": \"api_key " + KEY + " is not registered\"}").contentType(MediaType.APPLICATION_JSON));

        assertSafeFailure("Réponse HTTP 400", () -> adapter(KEY).fetchCpi());
    }

    @Test
    void networkErrorsDoNotLeakKey() {
        server.expect(requestTo(startsWith(URL))).andRespond(withException(new HttpTimeoutException("GET ?api_key=" + KEY)));
        server.expect(requestTo(startsWith(URL))).andRespond(withException(new IOException("GET ?api_key=" + KEY)));

        assertSafeFailure("Timeout après 30 s", () -> adapter(KEY).fetchCpi());
        assertSafeFailure("Source injoignable", () -> adapter(KEY).fetchCpi());
    }

    @Test
    void failsOnUnreadableBody() {
        server.expect(requestTo(startsWith(URL))).andRespond(json("{\"observations\": [{\"date\": \"?\", \"value\": \"1\"}]}"));

        assertSafeFailure("Réponse illisible", () -> adapter(KEY).fetchCpi());
    }

    @Test
    @DisplayName("Sans clé, aucun appel n'est émis")
    void failsWithoutKey() {
        assertThatThrownBy(() -> adapter("").fetchCpi())
                .isInstanceOf(ExternalSourceException.class).hasMessageContaining("FRED_API_KEY absente");
    }

    private static void assertSafeFailure(String message, ThrowableAssert.ThrowingCallable call) {
        Throwable error = catchThrowable(call);
        assertThat(error).isInstanceOf(ExternalSourceException.class).hasMessage(message).hasNoCause();
        assertThat(error.toString()).doesNotContain(KEY);
    }

    private static org.springframework.test.web.client.response.DefaultResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }

    private FredSeriesAdapter adapter(String key) {
        return new FredSeriesAdapter(builder.build(), TestProperties.withFredKey(key));
    }
}
