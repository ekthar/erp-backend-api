package com.ruledbooks.erp.image.infrastructure.storage.s3;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "storage.s3")
public record S3StorageProperties(
        String endpoint,
        String region,
        String bucket,
        String publicBaseUrl,
        boolean pathStyleAccess,
        long maxImageSizeBytes
) {

    public S3StorageProperties {
        region = region == null || region.isBlank() ? "us-east-1" : region;
        maxImageSizeBytes = maxImageSizeBytes <= 0 ? 10_000_000L : maxImageSizeBytes;
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalArgumentException("storage.s3.bucket must be configured");
        }
    }
}
