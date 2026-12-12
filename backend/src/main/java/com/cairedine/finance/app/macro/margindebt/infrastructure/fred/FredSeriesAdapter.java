package com.cairedine.finance.app.macro.margindebt.infrastructure.fred;

import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IFredSeriesPort;
import com.cairedine.finance.app.macro.margindebt.infrastructure.config.MarginDebtProperties;
import com.cairedine.finance.app.macro.margindebt.infrastructure.http.SourceHttp;
import com.cairedine.finance.app.shared.exceptions.ExternalSourceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * Séries mensuelles de l'API FRED. La clé d'API passe dans l'URL : aucune erreur ne doit la reprendre.
 */
@Component
@RequiredArgsConstructor
class FredSeriesAdapter implements IFredSeriesPort {

    /** Premier mois publié par la FINRA. */
    private static final String OBSERVATION_START = "1997-01-01";
    private static final String MISSING = ".";

    private final RestClient marginDebtRestClient;
    private final MarginDebtProperties properties;

    @Override
    public List<MonthlyValue> fetchSp500EndOfMonth() {
        return fetch("SP500", Map.of("frequency", "m", "aggregation_method", "eop"));
    }

    @Override
    public List<MonthlyValue> fetchCpi() {
        return fetch("CPIAUCSL", Map.of());
    }

    private List<MonthlyValue> fetch(String seriesId, Map<String, String> options) {
        if (!StringUtils.hasText(properties.fredApiKey())) {
            throw new ExternalSourceException("Clé FRED_API_KEY absente");
        }
        FredObservationsResponse response = SourceHttp.call(properties.readTimeout(), () -> marginDebtRestClient.get()
                .uri(uri(seriesId, options))
                .retrieve()
                .body(FredObservationsResponse.class));
        if (response == null || response.observations() == null) {
            throw new ExternalSourceException("Réponse FRED sans observations");
        }
        return SourceHttp.call(properties.readTimeout(), () -> response.observations().stream()
                .filter(observation -> !MISSING.equals(observation.value()))
                .map(observation -> new MonthlyValue(
                        YearMonth.from(LocalDate.parse(observation.date())), Double.parseDouble(observation.value())))
                .toList());
    }

    private URI uri(String seriesId, Map<String, String> options) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUri(properties.fredBaseUrl())
                .path("/fred/series/observations")
                .queryParam("series_id", seriesId)
                .queryParam("observation_start", OBSERVATION_START)
                .queryParam("file_type", "json");
        options.forEach(builder::queryParam);
        return builder.queryParam("api_key", "{key}").encode().buildAndExpand(properties.fredApiKey()).toUri();
    }
}
