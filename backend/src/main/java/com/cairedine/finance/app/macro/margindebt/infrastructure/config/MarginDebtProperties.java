package com.cairedine.finance.app.macro.margindebt.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

/**
 * Configuration {@code margin-debt.*}.
 */
@ConfigurationProperties("margin-debt")
public record MarginDebtProperties(
        URI finraUrl,
        URI fredBaseUrl,
        String fredApiKey,
        URI shillerUrl,
        Duration connectTimeout,
        Duration readTimeout
) {

    /** Masque la clé : un record l'écrirait en clair dans un log. */
    @Override
    public String toString() {
        return "MarginDebtProperties[finraUrl=%s, fredBaseUrl=%s, fredApiKey=***, shillerUrl=%s]"
                .formatted(finraUrl, fredBaseUrl, shillerUrl);
    }
}
