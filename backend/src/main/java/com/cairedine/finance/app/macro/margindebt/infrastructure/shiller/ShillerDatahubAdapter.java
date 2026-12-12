package com.cairedine.finance.app.macro.margindebt.infrastructure.shiller;

import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;
import com.cairedine.finance.app.macro.margindebt.domain.port.out.IShillerSp500Port;
import com.cairedine.finance.app.macro.margindebt.infrastructure.config.MarginDebtProperties;
import com.cairedine.finance.app.macro.margindebt.infrastructure.http.SourceHttp;
import com.cairedine.finance.app.shared.exceptions.ExternalSourceException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * S&amp;P 500 mensuel de Robert Shiller, republié en CSV par datahub.io (moyenne des cours du mois).
 */
@Component
@RequiredArgsConstructor
class ShillerDatahubAdapter implements IShillerSp500Port {

    private static final int MAX_BYTES = 5 * 1_048_576;

    private final RestClient marginDebtRestClient;
    private final MarginDebtProperties properties;

    @Override
    public List<MonthlyValue> fetchMonthlySp500() {
        return parse(SourceHttp.download(marginDebtRestClient, properties.shillerUrl(), MAX_BYTES, properties.readTimeout()));
    }

    /** Les champs du fichier sont des dates et des nombres, jamais entre guillemets. */
    static List<MonthlyValue> parse(byte[] csv) {
        List<String> lines = new String(csv, StandardCharsets.UTF_8).lines().toList();
        List<String> header = lines.isEmpty() ? List.of() : List.of(lines.getFirst().replace("\uFEFF", "").split(","));
        int dateColumn = header.indexOf("Date");
        int priceColumn = header.indexOf("SP500");
        if (dateColumn < 0 || priceColumn < 0) {
            throw new ExternalSourceException("Colonnes Date et SP500 introuvables dans le CSV Shiller");
        }

        List<MonthlyValue> values = new ArrayList<>();
        try {
            for (String line : lines.subList(1, lines.size())) {
                String[] cells = line.split(",", -1);
                if (cells.length > Math.max(dateColumn, priceColumn) && !cells[priceColumn].isBlank()) {
                    values.add(new MonthlyValue(YearMonth.from(LocalDate.parse(cells[dateColumn])),
                            Double.parseDouble(cells[priceColumn])));
                }
            }
        } catch (RuntimeException ex) {
            throw new ExternalSourceException("CSV Shiller illisible");
        }
        return values;
    }
}
