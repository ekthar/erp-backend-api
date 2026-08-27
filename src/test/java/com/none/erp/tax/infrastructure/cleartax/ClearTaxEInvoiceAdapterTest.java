package com.none.erp.tax.infrastructure.cleartax;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.tax.application.service.EInvoiceProvider;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClearTaxEInvoiceAdapterTest {

    @Test
    void mapsSuccessfulIrnResponse() throws Exception {
        HttpClient client = mock(HttpClient.class);
        HttpResponse<String> response = response(200, "{\"Success\":\"Y\",\"Irn\":\"irn-1\",\"AckNo\":123,\"AckDt\":\"2026-08-26 10:20:30\",\"SignedQRCode\":\"qr\"}");
        when(client.send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(response);

        EInvoiceProvider.Submission result = adapter(client).submit(
                new EInvoiceProvider.SubmissionRequest(1L, "idem-1", "29ABCDE1234F1Z5", "{\"Version\":\"1.1\"}"));

        assertThat(result.status()).isEqualTo("SUBMITTED");
        assertThat(result.irn()).isEqualTo("irn-1");
        assertThat(result.ackNumber()).isEqualTo("123");
        assertThat(result.ackAt()).isNotNull();
        assertThat(result.signedQr()).isEqualTo("qr");
        assertThat(result.responseJson()).contains("irn-1");
    }

    @Test
    void classifiesProviderValidationAsPermanentFailure() throws Exception {
        HttpClient client = mock(HttpClient.class);
        HttpResponse<String> response = response(200,
                "{\"Success\":\"N\",\"ErrorDetails\":[{\"error_code\":\"2150\",\"error_message\":\"Invalid GSTIN\"}]}");
        when(client.send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(response);

        EInvoiceProvider.Submission result = adapter(client).submit(
                new EInvoiceProvider.SubmissionRequest(1L, "idem-1", "29ABCDE1234F1Z5", "{}"));

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.errorMessage()).contains("2150", "Invalid GSTIN");
    }

    @Test
    void classifiesProviderServerErrorAsRetryable() throws Exception {
        HttpClient client = mock(HttpClient.class);
        HttpResponse<String> response = response(503, "{\"message\":\"temporarily unavailable\"}");
        when(client.send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(response);

        EInvoiceProvider.Submission result = adapter(client).submit(
                new EInvoiceProvider.SubmissionRequest(1L, "idem-1", "29ABCDE1234F1Z5", "{}"));

        assertThat(result.status()).isEqualTo("RETRYABLE_FAILURE");
        assertThat(result.errorMessage()).contains("temporarily unavailable");
    }

    @Test
    void cancelsIrnWithSellerGstinAndDocumentedReasonFields() throws Exception {
        HttpClient client = mock(HttpClient.class);
        HttpResponse<String> response = response(200,
                "{\"Success\":\"Y\",\"Irn\":\"irn-1\",\"CancelDate\":\"2026-08-26 10:20:30\"}");
        when(client.send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(response);

        EInvoiceProvider.Submission result = adapter(client).cancel(
                new EInvoiceProvider.CancellationRequest(1L, "29ABCDE1234F1Z5", "irn-1", "2", "Data entry mistake"));

        assertThat(result.status()).isEqualTo("CANCELLED");
        assertThat(result.irn()).isEqualTo("irn-1");
        verify(client).send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
    }

    @Test
    void transportFailureIsRetryable() throws Exception {
        HttpClient client = mock(HttpClient.class);
        when(client.send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenThrow(new IOException("connection reset"));

        EInvoiceProvider.Submission result = adapter(client).submit(
                new EInvoiceProvider.SubmissionRequest(1L, "idem-1", "29ABCDE1234F1Z5", "{}"));

        assertThat(result.status()).isEqualTo("RETRYABLE_FAILURE");
        assertThat(result.errorMessage()).contains("CLEARTAX_TRANSPORT_ERROR");
    }

    private ClearTaxEInvoiceAdapter adapter(HttpClient client) {
        var properties = new ClearTaxEInvoiceProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("https://api-sandbox.clear.in");
        properties.setAuthToken("test-token");
        properties.setRequestTimeoutSeconds(1);
        return new ClearTaxEInvoiceAdapter(client, new ObjectMapper(), properties);
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        return response;
    }
}
