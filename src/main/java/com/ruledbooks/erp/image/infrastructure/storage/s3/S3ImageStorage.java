package com.ruledbooks.erp.image.infrastructure.storage.s3;

import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Component
public class S3ImageStorage {

    private final S3Client s3Client;
    private final S3StorageProperties properties;

    public S3ImageStorage(S3Client s3Client, S3StorageProperties properties) {
        this.s3Client = s3Client;
        this.properties = properties;
    }

    public void put(
            String objectKey,
            byte[] content,
            String contentType
    ) {
        requireBucket();

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(properties.bucket())
                .key(objectKey)
                .contentType(contentType)
                .contentLength((long) content.length)
                .build();

        s3Client.putObject(request, RequestBody.fromBytes(content));
    }

    public void delete(String objectKey) {
        requireBucket();

        s3Client.deleteObject(
                DeleteObjectRequest.builder()
                        .bucket(properties.bucket())
                        .key(objectKey)
                        .build()
        );
    }

    public String uriFor(String objectKey) {
        requireBucket();

        if (properties.publicBaseUrl() == null || properties.publicBaseUrl().isBlank()) {
            throw new IllegalStateException("S3_PUBLIC_BASE_URL must be configured for product images");
        }

        return properties.publicBaseUrl().replaceAll("/$", "") + "/" + objectKey;
    }

    private void requireBucket() {
        if (properties.bucket() == null || properties.bucket().isBlank()) {
            throw new IllegalStateException("S3_BUCKET must be configured for product images");
        }
    }

    public long maxImageSizeBytes() {
        return properties.maxImageSizeBytes();
    }
}
