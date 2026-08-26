package com.none.erp.communication.infrastructure.provider;

import com.none.erp.communication.domain.model.CommunicationModels.DeliveryResult;
import com.none.erp.communication.domain.model.CommunicationModels.EmailMessage;
import com.none.erp.communication.infrastructure.config.SesEmailProperties;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;
import software.amazon.awssdk.services.sesv2.model.SendEmailResponse;
import software.amazon.awssdk.services.sesv2.model.SesV2Exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AmazonSesTransactionalEmailAdapterTest {
    @Test
    void sendsConfiguredMessageAndReturnsProviderId() {
        SesV2Client client = mock(SesV2Client.class);
        when(client.sendEmail((SendEmailRequest) any())).thenReturn(
                SendEmailResponse.builder().messageId("ses-message-id").build());
        SesEmailProperties properties = new SesEmailProperties();
        properties.setFrom("no-reply@example.com");
        properties.setReplyTo("support@example.com");
        AmazonSesTransactionalEmailAdapter adapter = new AmazonSesTransactionalEmailAdapter(client, properties);

        DeliveryResult result = adapter.send(new EmailMessage(
                "recipient@example.com", "Subject", "Text body", "<p>HTML body</p>"));

        assertThat(result.accepted()).isTrue();
        assertThat(result.providerMessageId()).isEqualTo("ses-message-id");
        verify(client).sendEmail(argThat((SendEmailRequest request) ->
                request.fromEmailAddress().equals("no-reply@example.com")
                        && request.destination().toAddresses().contains("recipient@example.com")
                        && request.replyToAddresses().contains("support@example.com")
                        && request.content().simple().subject().data().equals("Subject")));
    }

    @Test
    void classifiesTooManyRequestsAsRetryable() {
        SesV2Client client = mock(SesV2Client.class);
        when(client.sendEmail((SendEmailRequest) any())).thenThrow(
                SesV2Exception.builder().statusCode(429).message("throttled").build());
        SesEmailProperties properties = new SesEmailProperties();
        properties.setFrom("no-reply@example.com");
        AmazonSesTransactionalEmailAdapter adapter = new AmazonSesTransactionalEmailAdapter(client, properties);

        DeliveryResult result = adapter.send(new EmailMessage(
                "recipient@example.com", "Subject", "Text body", null));

        assertThat(result.accepted()).isFalse();
        assertThat(result.retryable()).isTrue();
    }

    @Test
    void classifiesInvalidSenderAsPermanent() {
        SesV2Client client = mock(SesV2Client.class);
        when(client.sendEmail((SendEmailRequest) any())).thenThrow(
                SesV2Exception.builder().statusCode(400).message("invalid sender").build());
        SesEmailProperties properties = new SesEmailProperties();
        properties.setFrom("no-reply@example.com");
        AmazonSesTransactionalEmailAdapter adapter = new AmazonSesTransactionalEmailAdapter(client, properties);

        DeliveryResult result = adapter.send(new EmailMessage(
                "recipient@example.com", "Subject", "Text body", null));

        assertThat(result.accepted()).isFalse();
        assertThat(result.retryable()).isFalse();
    }
}
