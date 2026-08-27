package com.none.erp.payment.infrastructure.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.payment.application.gateway.PaymentGateway;
import com.none.erp.payment.infrastructure.gateway.razorpay.RazorpayPaymentGateway;
import com.none.erp.payment.infrastructure.gateway.razorpay.RazorpayProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Wires the Razorpay gateway adapter. The {@link PaymentGateway} bean only
 * exists when {@code erp.payment.gateway.razorpay.enabled=true} and valid
 * credentials are configured; {@link com.none.erp.payment.application.service.PaymentGatewayService}
 * degrades to record-only behaviour when the bean is absent.
 */
@Configuration
@EnableConfigurationProperties(RazorpayProperties.class)
public class PaymentGatewayConfig {

    @Bean
    @ConditionalOnProperty(prefix = "erp.payment.gateway.razorpay", name = "enabled", havingValue = "true")
    public PaymentGateway razorpayPaymentGateway(RazorpayProperties properties, RestClient.Builder restClientBuilder) {
        return new RazorpayPaymentGateway(properties, restClientBuilder);
    }
}