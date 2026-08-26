package com.none.erp.communication.infrastructure.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;

import com.none.erp.communication.domain.port.TransactionalEmailPort;
import com.none.erp.communication.infrastructure.provider.AmazonSesTransactionalEmailAdapter;

/**
 * Registers the SES client and the transactional email adapter as explicit
 * {@code @Bean} methods inside one configuration class. Conditions on plain
 * component-scanned beans ({@code @ConditionalOnBean}) have no guaranteed
 * evaluation order, which could silently drop the adapter and strand outbox
 * messages in PENDING; co-locating the beans here makes their coexistence
 * deterministic.
 */
@Configuration
@EnableConfigurationProperties({SesEmailProperties.class, SmsProperties.class})
public class SesConfiguration {

    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(prefix = "communications.email", name = "enabled", havingValue = "true")
    public SesV2Client sesV2Client(SesEmailProperties properties) {
        if (properties.getFrom() == null || properties.getFrom().isBlank()) {
            throw new IllegalStateException("communications.email.from must be configured when SES email is enabled");
        }
        return SesV2Client.builder()
                .region(Region.of(properties.getRegion()))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "communications.email", name = "enabled", havingValue = "true")
    public TransactionalEmailPort transactionalEmailPort(SesV2Client sesV2Client, SesEmailProperties properties) {
        return new AmazonSesTransactionalEmailAdapter(sesV2Client, properties);
    }
}
