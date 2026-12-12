package com.cairedine.finance.app.macro.margindebt.infrastructure.web.mapper;

import com.cairedine.finance.app.macro.margindebt.domain.model.AdjustmentMode;
import com.cairedine.finance.app.macro.margindebt.domain.model.MarginDebtQuery;
import com.cairedine.finance.app.shared.exceptions.InvalidQueryParameterException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.YearMonth;
import java.util.regex.Pattern;

/**
 * Lit les paramètres HTTP. Un paramètre absent ou vide prend sa valeur par défaut.
 * Ils sont reçus en texte pour que toute erreur de format ait le code {@code INVALID_QUERY_PARAMETER}.
 */
@Component
public class MarginDebtQueryMapper {

    private static final Pattern MONTH = Pattern.compile("\\d{4}-\\d{2}");

    public MarginDebtQuery toQuery(String mode, String threshold, String from, String to) {
        return new MarginDebtQuery(parseMode(mode), parseThreshold(threshold), parseMonth("from", from), parseMonth("to", to));
    }

    private static AdjustmentMode parseMode(String value) {
        if (isAbsent(value)) {
            return AdjustmentMode.REAL;
        }
        return switch (value) {
            case "real" -> AdjustmentMode.REAL;
            case "nominal" -> AdjustmentMode.NOMINAL;
            default -> throw new InvalidQueryParameterException("mode doit valoir real ou nominal");
        };
    }

    private static double parseThreshold(String value) {
        if (isAbsent(value)) {
            return MarginDebtQuery.DEFAULT_THRESHOLD;
        }
        try {
            return new BigDecimal(value).doubleValue();
        } catch (NumberFormatException ex) {
            throw new InvalidQueryParameterException("threshold doit être un nombre");
        }
    }

    private static YearMonth parseMonth(String name, String value) {
        if (isAbsent(value)) {
            return null;
        }
        try {
            if (MONTH.matcher(value).matches()) {
                return YearMonth.parse(value);
            }
        } catch (DateTimeException ex) {
            // Mois hors de 01-12 : même erreur qu'un format invalide.
        }
        throw new InvalidQueryParameterException(name + " doit être au format AAAA-MM");
    }

    private static boolean isAbsent(String value) {
        return value == null || value.isBlank();
    }
}
