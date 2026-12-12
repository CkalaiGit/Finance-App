package com.cairedine.finance.app.macro.margindebt.infrastructure.fred;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Réponse de {@code /fred/series/observations}. Une valeur manquante est représentée par « . ».
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record FredObservationsResponse(List<Observation> observations) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Observation(String date, String value) {
    }
}
