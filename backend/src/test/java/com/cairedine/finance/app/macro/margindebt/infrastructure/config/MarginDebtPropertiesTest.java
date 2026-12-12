package com.cairedine.finance.app.macro.margindebt.infrastructure.config;

import com.cairedine.finance.app.macro.margindebt.infrastructure.TestProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MarginDebtPropertiesTest {

    @Test
    void toStringMasksFredKey() {
        assertThat(TestProperties.withFredKey(TestProperties.FRED_KEY).toString())
                .contains("https://fred.test").doesNotContain(TestProperties.FRED_KEY);
    }
}
