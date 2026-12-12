package com.cairedine.finance.app.macro.margindebt.infrastructure.shiller;

import com.cairedine.finance.app.macro.margindebt.domain.model.MonthlyValue;
import com.cairedine.finance.app.macro.margindebt.infrastructure.TestProperties;
import com.cairedine.finance.app.shared.exceptions.ExternalSourceException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.YearMonth;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ShillerDatahubAdapterTest {

    @Test
    @DisplayName("Colonnes Date et SP500, lignes sans cours ignorées")
    void parsesCsv() throws IOException {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://shiller.test/data.csv")).andRespond(withSuccess(
                new ClassPathResource("margindebt/shiller-sample.csv").getContentAsByteArray(), new MediaType("text", "csv")));

        assertThat(new ShillerDatahubAdapter(builder.build(), TestProperties.withFredKey("")).fetchMonthlySp500())
                .containsExactly(
                        new MonthlyValue(YearMonth.of(2016, 10), 2143.02),
                        new MonthlyValue(YearMonth.of(2016, 11), 2164.99));
    }

    @Test
    void acceptsByteOrderMark() {
        assertThat(ShillerDatahubAdapter.parse("\uFEFFDate,SP500\n2016-11-01,2164.99\n".getBytes(UTF_8))).hasSize(1);
    }

    @Test
    void failsOnUnexpectedContent() {
        assertThatThrownBy(() -> ShillerDatahubAdapter.parse("<html></html>".getBytes(UTF_8)))
                .isInstanceOf(ExternalSourceException.class).hasMessageContaining("introuvables");
        assertThatThrownBy(() -> ShillerDatahubAdapter.parse("Date,SP500\n2016-11-01,abc\n".getBytes(UTF_8)))
                .isInstanceOf(ExternalSourceException.class).hasMessageContaining("illisible");
    }
}
