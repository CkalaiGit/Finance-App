package com.cairedine.finance.app.macro.margindebt.infrastructure.finra;

import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyDebt;
import com.cairedine.finance.app.macro.margindebt.infrastructure.TestProperties;
import com.cairedine.finance.app.shared.exceptions.ExternalSourceException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class FinraXlsxAdapterTest {

    @Test
    @DisplayName("En-tête hors de la première ligne, notes et lignes incomplètes ignorées, M$ convertis en Md$")
    void parsesWorkbook() throws IOException {
        assertThat(fetch(withSuccess(resource("finra-sample.xlsx"), MediaType.APPLICATION_OCTET_STREAM))).containsExactly(
                new MonthlyDebt(YearMonth.of(2025, 3), 880.316),
                new MonthlyDebt(YearMonth.of(2025, 2), 918.144),
                new MonthlyDebt(YearMonth.of(2025, 1), 937.253));
    }

    @Test
    void failsWhenDebtColumnIsMissing() throws IOException {
        byte[] content = resource("finra-without-debt-column.xlsx");

        assertThatThrownBy(() -> fetch(withSuccess(content, MediaType.APPLICATION_OCTET_STREAM)))
                .isInstanceOf(ExternalSourceException.class).hasMessageContaining("introuvable");
    }

    @Test
    void failsOnUnreadableFile() {
        assertThatThrownBy(() -> fetch(withSuccess("<html></html>", MediaType.TEXT_HTML)))
                .isInstanceOf(ExternalSourceException.class).hasMessageContaining("illisible");
    }

    @Test
    void failsOnHttpError() {
        assertThatThrownBy(() -> fetch(withStatus(HttpStatus.FORBIDDEN)))
                .isInstanceOf(ExternalSourceException.class).hasMessage("Réponse HTTP 403");
    }

    @Test
    @DisplayName("Un fichier de plus de 20 Mo est refusé")
    void rejectsOversizedFile() {
        assertThatThrownBy(() -> fetch(withSuccess(new byte[20 * 1_048_576 + 1], MediaType.APPLICATION_OCTET_STREAM)))
                .isInstanceOf(ExternalSourceException.class).hasMessageContaining("20 Mo");
    }

    private static List<MonthlyDebt> fetch(ResponseCreator response) {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://finra.test/stats.xlsx")).andRespond(response);
        return new FinraXlsxAdapter(builder.build(), TestProperties.withFredKey("")).fetchMonthlyDebts();
    }

    private static byte[] resource(String name) throws IOException {
        return new ClassPathResource("margindebt/" + name).getContentAsByteArray();
    }
}
