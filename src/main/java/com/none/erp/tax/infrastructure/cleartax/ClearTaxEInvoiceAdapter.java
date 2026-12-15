package com.none.erp.tax.infrastructure.cleartax;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.tax.application.service.EInvoiceProvider;
import com.none.erp.tax.domain.model.EInvoiceSubmissionStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.StringJoiner;

public final class ClearTaxEInvoiceAdapter implements EInvoiceProvider {
    private static final Logger log = LoggerFactory.getLogger(ClearTaxEInvoiceAdapter.class);
    private static final DateTimeFormatter CLEARTAX_ACK_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final ClearTaxEInvoiceProperties properties;

    public ClearTaxEInvoiceAdapter(HttpClient httpClient,
                                   ObjectMapper objectMapper,
                                   ClearTaxEInvoiceProperties properties) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public Submission submit(SubmissionRequest request) {
        URI endpoint = URI.create(trimTrailingSlash(properties.getBaseUrl()) + "/einv/v1/govt/api/Invoice/");
        HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint)
                .timeout(java.time.Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
                .header("x-cleartax-auth-token", properties.getAuthToken())
                .header("x-cleartax-product", "EInvoice")
                .header("gstin", request.sellerGstin())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(request.payloadJson()));
        if (properties.getBranch() != null && !properties.getBranch().isBlank()) {
            builder.header("branch", properties.getBranch());
        }

        try {
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            return parseResponse(response.statusCode(), response.body());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("ClearTax e-invoice request was interrupted");
            return retryable("CLEARTAX_INTERRUPTED", "The e-invoice provider request was interrupted");
        } catch (IOException | RuntimeException exception) {
            log.warn("ClearTax e-invoice request failed before a provider response was received", exception);
            return retryable("CLEARTAX_TRANSPORT_ERROR", "The e-invoice provider was temporarily unavailable");
        }
    }

    @Override
    public Submission cancel(CancellationRequest request) {
        URI endpoint = URI.create(trimTrailingSlash(properties.getBaseUrl()) + "/einv/v1/govt/api/Cancel");
        String payload;
        try {
            var body = objectMapper.createObjectNode();
            body.put("irn", request.irn());
            body.put("CnlRsn", request.reasonCode());
            body.put("CnlRem", request.remarks());
            payload = objectMapper.writeValueAsString(body);
        } catch (IOException exception) {
            return permanentFailure("CLEARTAX_REQUEST_SERIALIZATION", "The e-invoice cancellation request could not be serialized");
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint)
                .timeout(java.time.Duration.ofSeconds(properties.getRequestTimeoutSeconds()))
                .header("x-cleartax-auth-token", properties.getAuthToken())
                .header("x-cleartax-product", "EInvoice")
                .header("gstin", request.sellerGstin())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload));
        if (properties.getBranch() != null && !properties.getBranch().isBlank()) builder.header("branch", properties.getBranch());
        try {
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode root = objectMapper.readTree(response.body() == null ? "" : response.body());
            if (response.statusCode() >= 200 && response.statusCode() < 300 && "Y".equalsIgnoreCase(root.path("Success").asText())) {
                return new Submission(EInvoiceSubmissionStatus.CANCELLED.code(), text(root, "Irn") == null ? request.irn() : text(root, "Irn"),
                        null, parseAckAt(text(root, "CancelDate")), null, response.body(), null);
            }
            String message = errors(root);
            return response.statusCode() == 408 || response.statusCode() == 429 || response.statusCode() >= 500
                    ? retryable("CLEARTAX_CANCEL_HTTP_" + response.statusCode(), message)
                    : permanentFailure("CLEARTAX_CANCEL_REJECTED", message);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return retryable("CLEARTAX_CANCEL_INTERRUPTED", "The e-invoice cancellation request was interrupted");
        } catch (IOException | RuntimeException exception) {
            log.warn("ClearTax e-invoice cancellation failed before a provider response was received", exception);
            return retryable("CLEARTAX_CANCEL_TRANSPORT_ERROR", "The e-invoice cancellation provider was temporarily unavailable");
        }
    }

    private Submission parseResponse(int httpStatus, String body) {
        String rawResponse = body == null ? "" : body;
        JsonNode root;
        try {
            root = objectMapper.readTree(rawResponse);
        } catch (IOException exception) {
            return httpStatus >= 500 || httpStatus == 429
                    ? retryable("CLEARTAX_INVALID_RESPONSE", "The e-invoice provider returned an invalid response")
                    : permanentFailure("CLEARTAX_INVALID_RESPONSE", "The e-invoice provider returned an invalid response");
        }

        if (httpStatus < 200 || httpStatus >= 300) {
            String message = errors(root);
            return httpStatus == 408 || httpStatus == 429 || httpStatus >= 500
                    ? retryable("CLEARTAX_HTTP_" + httpStatus, message)
                    : permanentFailure("CLEARTAX_HTTP_" + httpStatus, message);
        }

        if ("Y".equalsIgnoreCase(root.path("Success").asText())) {
            return new Submission(
                    EInvoiceSubmissionStatus.SUBMITTED.code(),
                    text(root, "Irn"),
                    text(root, "AckNo"),
                    parseAckAt(text(root, "AckDt")),
                    text(root, "SignedQRCode"),
                    rawResponse,
                    null);
        }
        return permanentFailure("CLEARTAX_REJECTED", errors(root));
    }

    private String errors(JsonNode root) {
        StringJoiner joiner = new StringJoiner("; ");
        JsonNode details = root.path("ErrorDetails");
        if (details.isArray()) {
            for (JsonNode detail : details) {
                String code = detail.path("error_code").asText("");
                String message = detail.path("error_message").asText("");
                if (!code.isBlank() || !message.isBlank()) joiner.add(code + (code.isBlank() ? "" : ": ") + message);
            }
        }
        if (joiner.length() == 0 && root.path("message").isTextual()) joiner.add(root.path("message").asText());
        return joiner.length() == 0 ? "The e-invoice provider rejected the request" : joiner.toString();
    }

    private OffsetDateTime parseAckAt(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return OffsetDateTime.parse(value);
        } catch (DateTimeParseException ignored) {
            try {
                return java.time.LocalDateTime.parse(value, CLEARTAX_ACK_TIME).atZone(INDIA).toOffsetDateTime();
            } catch (DateTimeParseException invalid) {
                return null;
            }
        }
    }

    private String text(JsonNode root, String name) {
        JsonNode node = root.get(name);
        return node == null || node.isNull() ? null : node.asText();
    }

    private Submission retryable(String code, String message) {
        return new Submission(EInvoiceSubmissionStatus.RETRYABLE_FAILURE.code(), null, null, null, null, null, code + ": " + message);
    }

    private Submission permanentFailure(String code, String message) {
        return new Submission(EInvoiceSubmissionStatus.FAILED.code(), null, null, null, null, null, code + ": " + message);
    }

    private String trimTrailingSlash(String value) {
        String result = value;
        while (result.endsWith("/")) result = result.substring(0, result.length() - 1);
        return result;
    }
}
