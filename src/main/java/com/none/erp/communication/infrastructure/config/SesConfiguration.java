package com.none.erp.communication.infrastructure.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;

@Configuration
@EnableConfigurationProperties(SesEmailProperties.class)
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
}
