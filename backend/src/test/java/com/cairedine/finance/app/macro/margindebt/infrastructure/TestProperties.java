package com.cairedine.finance.app.macro.margindebt.infrastructure;

import com.cairedine.finance.app.macro.margindebt.infrastructure.config.MarginDebtProperties;

import java.net.URI;
import java.time.Duration;

/** Configuration commune aux tests d'adapters. */
public final class TestProperties {

    public static final String FRED_KEY = "cle-fred-de-test-42";

    private TestProperties() {
    }

    public static MarginDebtProperties withFredKey(String key) {
        return new MarginDebtProperties(URI.create("https://finra.test/stats.xlsx"), URI.create("https://fred.test"), key,
                URI.create("https://shiller.test/data.csv"), Duration.ofSeconds(10), Duration.ofSeconds(30));
    }
}
