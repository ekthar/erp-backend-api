package com.none.erp.tax.infrastructure.cleartax;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.tax.application.service.EInvoiceProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
@EnableConfigurationProperties(ClearTaxEInvoiceProperties.class)
public class ClearTaxEInvoiceConfiguration {

    @Bean
    @ConditionalOnProperty(prefix = "tax.einvoice.cleartax", name = "enabled", havingValue = "true")
    public EInvoiceProvider clearTaxEInvoiceProvider(ClearTaxEInvoiceProperties properties,
                                                       ObjectMapper objectMapper) {
        validate(properties);
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(properties.getConnectTimeoutSeconds()))
                .build();
        return new ClearTaxEInvoiceAdapter(httpClient, objectMapper, properties);
    }

    private void validate(ClearTaxEInvoiceProperties properties) {
        if (properties.getBaseUrl() == null || properties.getBaseUrl().isBlank()) {
            throw new IllegalStateException("tax.einvoice.cleartax.base-url must be configured when ClearTax is enabled");
        }
        if (properties.getAuthToken() == null || properties.getAuthToken().isBlank()) {
            throw new IllegalStateException("tax.einvoice.cleartax.auth-token must be configured when ClearTax is enabled");
        }
        if (properties.getRequestTimeoutSeconds() <= 0 || properties.getConnectTimeoutSeconds() <= 0) {
            throw new IllegalStateException("ClearTax HTTP timeouts must be positive");
        }
    }
}
