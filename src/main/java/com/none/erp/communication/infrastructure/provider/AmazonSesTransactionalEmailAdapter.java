package com.none.erp.communication.infrastructure.provider;

import com.none.erp.communication.domain.model.CommunicationModels.DeliveryResult;
import com.none.erp.communication.domain.model.CommunicationModels.EmailMessage;
import com.none.erp.communication.domain.port.TransactionalEmailPort;
import com.none.erp.communication.infrastructure.config.SesEmailProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.Body;
import software.amazon.awssdk.services.sesv2.model.Content;
import software.amazon.awssdk.services.sesv2.model.Destination;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.Message;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;
import software.amazon.awssdk.services.sesv2.model.SendEmailResponse;
import software.amazon.awssdk.services.sesv2.model.SesV2Exception;

@Component
@ConditionalOnBean(SesV2Client.class)
public class AmazonSesTransactionalEmailAdapter implements TransactionalEmailPort {
    private static final Logger log = LoggerFactory.getLogger(AmazonSesTransactionalEmailAdapter.class);

    private final SesV2Client client;
    private final SesEmailProperties properties;

    public AmazonSesTransactionalEmailAdapter(SesV2Client client, SesEmailProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    @Override
    public DeliveryResult send(EmailMessage message) {
        try {
            SendEmailRequest.Builder request = SendEmailRequest.builder()
                    .fromEmailAddress(properties.getFrom())
                    .destination(Destination.builder().toAddresses(message.to()).build())
                    .content(EmailContent.builder()
                            .simple(Message.builder()
                                    .subject(Content.builder().data(message.subject()).charset("UTF-8").build())
                                    .body(Body.builder()
                                            .text(Content.builder().data(message.textBody()).charset("UTF-8").build())
                                            .html(message.htmlBody() == null || message.htmlBody().isBlank()
                                                    ? null
                                                    : Content.builder().data(message.htmlBody()).charset("UTF-8").build())
                                            .build())
                                    .build())
                            .build());
            if (properties.getReplyTo() != null && !properties.getReplyTo().isBlank()) {
                request.replyToAddresses(properties.getReplyTo());
            }

            SendEmailResponse response = client.sendEmail(request.build());
            log.info("Transactional email accepted by SES with provider message id {}", response.messageId());
            return DeliveryResult.accepted(response.messageId());
        } catch (SesV2Exception exception) {
            int statusCode = exception.statusCode();
            boolean retryable = statusCode == 429 || statusCode >= 500;
            String code = exception.awsErrorDetails() == null || exception.awsErrorDetails().errorCode() == null
                    ? "SES_ERROR"
                    : exception.awsErrorDetails().errorCode();
            String messageText = exception.awsErrorDetails() == null || exception.awsErrorDetails().errorMessage() == null
                    ? "Amazon SES rejected the email request"
                    : exception.awsErrorDetails().errorMessage();
            log.warn("Amazon SES email delivery failed with code {} and HTTP status {}", code, statusCode);
            return retryable
                    ? DeliveryResult.retryableFailure(code, messageText)
                    : DeliveryResult.permanentFailure(code, messageText);
        } catch (RuntimeException exception) {
            log.warn("Amazon SES email delivery failed due to a client/runtime error", exception);
            return DeliveryResult.retryableFailure("SES_CLIENT_ERROR", "The email provider client failed temporarily");
        }
    }
}
