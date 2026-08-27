package com.none.erp.payment.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.payment.application.dto.PaymentGatewayDto.CreateGatewayOrderRequest;
import com.none.erp.payment.application.dto.PaymentGatewayDto.GatewayOrderResponse;
import com.none.erp.payment.application.dto.PaymentGatewayDto.WebhookAcknowledgement;
import com.none.erp.payment.application.gateway.PaymentGateway;
import com.none.erp.payment.application.gateway.PaymentGateway.GatewayOrder;
import com.none.erp.payment.application.gateway.PaymentGateway.GatewayOrderRequest;
import com.none.erp.payment.application.gateway.PaymentGateway.GatewayRefund;
import com.none.erp.payment.application.gateway.PaymentGateway.GatewayRefundRequest;
import com.none.erp.payment.domain.model.Payment;
import com.none.erp.payment.domain.model.PaymentTransaction;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.payment.domain.repository.PaymentRepository;
import com.none.erp.payment.domain.repository.PaymentTransactionRepository;
import com.none.erp.payment.domain.repository.RefundRepository;
import com.none.erp.payment.infrastructure.gateway.razorpay.RazorpayProperties;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PaymentGatewayServiceTest {

    private static final String WEBHOOK_SECRET = "whsec_test_secret";

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private RefundRepository refundRepository;

    @Mock
    private ObjectProvider<PaymentGateway> gatewayProvider;

    @Mock
    private PaymentGateway gateway;

    private PaymentGatewayService service;

    @BeforeEach
    void setUp() {
        service = new PaymentGatewayService(
                paymentRepository,
                transactionRepository,
                refundRepository,
                gatewayProvider,
                new RazorpayProperties(true, "key_id_test", "key_secret_test",
                        "https://api.razorpay.com/v1", WEBHOOK_SECRET),
                new ObjectMapper()
        );
    }

    @AfterEach
    void clearSecurityContext() {
        CurrentUserContext.clear();
    }

    private Payment payment(BigDecimal amount, String status) {
        return new Payment(7L, 42L, 11L, 3L, amount, "INR", null, null, status,
                OffsetDateTime.now(), 5L, OffsetDateTime.now());
    }

    private String signed(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Test
    void createGatewayOrderFailsWhenNoGatewayIsConfigured() {
        CurrentUserContext.set(1L, 42L);
        when(gatewayProvider.getIfAvailable()).thenReturn(null);

        assertThatThrownBy(() -> service.createGatewayOrder(7L, null, new CreateGatewayOrderRequest("req-1")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not configured");
    }

    @Test
    void createGatewayOrderCreatesOrderAndLogsTheAttempt() {
        CurrentUserContext.set(1L, 42L);
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(paymentRepository.findByIdAndOrganizationId(7L, 42L))
                .thenReturn(Optional.of(payment(new BigDecimal("500.00"), "PENDING")));
        when(gateway.providerCode()).thenReturn("RAZORPAY");
        when(gateway.createOrder(argThat(request -> true)))
                .thenReturn(new GatewayOrder("order_NxfA", "INR", 50000L));

        GatewayOrderResponse response = service.createGatewayOrder(7L, null, new CreateGatewayOrderRequest("req-1"));

        assertThat(response.provider()).isEqualTo("RAZORPAY");
        assertThat(response.gatewayOrderId()).isEqualTo("order_NxfA");
        assertThat(response.amountMinor()).isEqualTo(50000L);
        assertThat(response.currency()).isEqualTo("INR");
        assertThat(response.keyId()).isEqualTo("key_id_test");

        verify(gateway).createOrder(argThat((GatewayOrderRequest request) ->
                "payment:7".equals(request.receipt())
                        && request.amountMinor() == 50000L
                        && request.paymentId() == 7L
                        && request.organizationId() == 42L));

        ArgumentCaptor<PaymentTransaction> captor = ArgumentCaptor.forClass(PaymentTransaction.class);
        verify(transactionRepository).save(captor.capture());
        assertThat(captor.getValue().getPaymentId()).isEqualTo(7L);
        assertThat(captor.getValue().getProvider()).isEqualTo("RAZORPAY");
        assertThat(captor.getValue().getProviderTransactionId()).isEqualTo("order_NxfA");
        assertThat(captor.getValue().getRequestId()).isEqualTo("req-1");
        assertThat(captor.getValue().getStatus()).isEqualTo("ORDER_CREATED");
    }

    @Test
    void createGatewayOrderRejectsACompletedPayment() {
        CurrentUserContext.set(1L, 42L);
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(paymentRepository.findByIdAndOrganizationId(7L, 42L))
                .thenReturn(Optional.of(payment(new BigDecimal("500.00"), "COMPLETED")));

        assertThatThrownBy(() -> service.createGatewayOrder(7L, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already completed");

        verify(gateway, never()).createOrder(argThat(request -> true));
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void rejectsAWebhookWithAnInvalidSignature() {
        String payload = "{\"event\":\"payment.captured\"}";

        assertThatThrownBy(() -> service.handleWebhook("deadbeef", payload))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("signature");

        verify(transactionRepository, never()).save(any());
    }

    @Test
    void capturedWebhookLogsConfirmationAndCompletesThePayment() {
        String payload = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{"
                + "\"id\":\"pay_NxfA\",\"order_id\":\"order_NxfA\",\"status\":\"captured\"}}}}";
        when(transactionRepository.existsByProviderAndTransactionIdAndStatus(
                "RAZORPAY", "pay_NxfA", "CAPTURED")).thenReturn(false);
        when(transactionRepository.findLatestByProviderAndTransactionId("RAZORPAY", "order_NxfA"))
                .thenReturn(Optional.of(new PaymentTransaction(1L, 7L, "RAZORPAY", "order_NxfA",
                        null, null, "Gateway order created", "ORDER_CREATED", OffsetDateTime.now(),
                        OffsetDateTime.now())));

        WebhookAcknowledgement acknowledgement = service.handleWebhook(signed(payload), payload);

        assertThat(acknowledgement.processed()).isTrue();
        assertThat(acknowledgement.event()).isEqualTo("payment.captured");

        ArgumentCaptor<PaymentTransaction> captor = ArgumentCaptor.forClass(PaymentTransaction.class);
        verify(transactionRepository).save(captor.capture());
        assertThat(captor.getValue().getPaymentId()).isEqualTo(7L);
        assertThat(captor.getValue().getProviderTransactionId()).isEqualTo("pay_NxfA");
        assertThat(captor.getValue().getStatus()).isEqualTo("CAPTURED");
        verify(paymentRepository).updateStatus(7L, "COMPLETED");
    }

    @Test
    void duplicateCapturedWebhookIsIgnoredForIdempotency() {
        String payload = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{"
                + "\"id\":\"pay_NxfA\",\"order_id\":\"order_NxfA\",\"status\":\"captured\"}}}}";
        when(transactionRepository.existsByProviderAndTransactionIdAndStatus(
                "RAZORPAY", "pay_NxfA", "CAPTURED")).thenReturn(true);

        service.handleWebhook(signed(payload), payload);

        verify(transactionRepository, never()).save(any());
        verify(paymentRepository, never()).updateStatus(anyLong(), anyString());
    }

    @Test
    void capturedWebhookForAnUnknownOrderIsIgnored() {
        String payload = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{"
                + "\"id\":\"pay_X\",\"order_id\":\"order_UNKNOWN\",\"status\":\"captured\"}}}}";
        when(transactionRepository.existsByProviderAndTransactionIdAndStatus(
                "RAZORPAY", "pay_X", "CAPTURED")).thenReturn(false);
        when(transactionRepository.findLatestByProviderAndTransactionId("RAZORPAY", "order_UNKNOWN"))
                .thenReturn(Optional.empty());

        service.handleWebhook(signed(payload), payload);

        verify(transactionRepository, never()).save(any());
        verify(paymentRepository, never()).updateStatus(anyLong(), anyString());
    }

    @Test
    void failedWebhookMarksThePaymentFailed() {
        String payload = "{\"event\":\"payment.failed\",\"payload\":{\"payment\":{\"entity\":{"
                + "\"id\":\"pay_NxfA\",\"order_id\":\"order_NxfA\",\"status\":\"failed\"}}}}";
        when(transactionRepository.existsByProviderAndTransactionIdAndStatus(
                "RAZORPAY", "pay_NxfA", "FAILED")).thenReturn(false);
        when(transactionRepository.findLatestByProviderAndTransactionId("RAZORPAY", "order_NxfA"))
                .thenReturn(Optional.of(new PaymentTransaction(1L, 7L, "RAZORPAY", "order_NxfA",
                        null, null, "Gateway order created", "ORDER_CREATED", OffsetDateTime.now(),
                        OffsetDateTime.now())));

        service.handleWebhook(signed(payload), payload);

        verify(paymentRepository).updateStatus(7L, "FAILED");
    }

    @Test
    void refundProcessedWebhookMarksTheRefundProcessedAndLogsIt() {
        String payload = "{\"event\":\"refund.processed\",\"payload\":{\"refund\":{\"entity\":{"
                + "\"id\":\"rfnd_1\",\"payment_id\":\"pay_NxfA\",\"status\":\"processed\"}}}}";
        when(refundRepository.findByGatewayRefundId("rfnd_1"))
                .thenReturn(Optional.of(new Refund(9L, 42L, 11L, 7L, "REF-9",
                        new BigDecimal("100.00"), "damaged", "APPROVED", OffsetDateTime.now())));
        when(transactionRepository.findLatestByProviderAndTransactionId("RAZORPAY", "pay_NxfA"))
                .thenReturn(Optional.of(new PaymentTransaction(1L, 7L, "RAZORPAY", "pay_NxfA",
                        null, null, "Webhook confirmation", "CAPTURED", OffsetDateTime.now(),
                        OffsetDateTime.now())));

        service.handleWebhook(signed(payload), payload);

        verify(refundRepository).updateStatus(9L, "PROCESSED");

        ArgumentCaptor<PaymentTransaction> captor = ArgumentCaptor.forClass(PaymentTransaction.class);
        verify(transactionRepository).save(captor.capture());
        assertThat(captor.getValue().getPaymentId()).isEqualTo(7L);
        assertThat(captor.getValue().getStatus()).isEqualTo("REFUND_PROCESSED");
    }

    @Test
    void initiateGatewayRefundReturnsEmptyWhenNoGatewayIsConfigured() {
        when(gatewayProvider.getIfAvailable()).thenReturn(null);

        assertThat(service.initiateGatewayRefund(
                7L, new BigDecimal("100.00"), "REF-9", "damaged")).isEmpty();
    }

    @Test
    void initiateGatewayRefundReturnsEmptyWithoutACapturedGatewayTransaction() {
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(transactionRepository.findLatestByProviderAndPaymentIdAndStatus("RAZORPAY", 7L, "CAPTURED"))
                .thenReturn(Optional.empty());

        assertThat(service.initiateGatewayRefund(
                7L, new BigDecimal("100.00"), "REF-9", "damaged")).isEmpty();

        verify(gateway, never()).createRefund(any());
    }

    @Test
    void initiateGatewayRefundCallsTheGatewayAndLogsTheRefund() {
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(transactionRepository.findLatestByProviderAndPaymentIdAndStatus("RAZORPAY", 7L, "CAPTURED"))
                .thenReturn(Optional.of(new PaymentTransaction(2L, 7L, "RAZORPAY", "pay_NxfA",
                        null, null, "Webhook confirmation", "CAPTURED", OffsetDateTime.now(),
                        OffsetDateTime.now())));
        when(gateway.providerCode()).thenReturn("RAZORPAY");
        when(gateway.createRefund(any(GatewayRefundRequest.class)))
                .thenReturn(new GatewayRefund("rfnd_1", "pending"));

        Optional<String> refundId = service.initiateGatewayRefund(
                7L, new BigDecimal("100.00"), "REF-9", "damaged");

        assertThat(refundId).contains("rfnd_1");
        verify(gateway).createRefund(argThat((GatewayRefundRequest request) ->
                "pay_NxfA".equals(request.gatewayPaymentId())
                        && request.amountMinor() == 10000L
                        && "damaged".equals(request.reason())));

        ArgumentCaptor<PaymentTransaction> captor = ArgumentCaptor.forClass(PaymentTransaction.class);
        verify(transactionRepository).save(captor.capture());
        assertThat(captor.getValue().getPaymentId()).isEqualTo(7L);
        assertThat(captor.getValue().getProviderTransactionId()).isEqualTo("rfnd_1");
        assertThat(captor.getValue().getRequestId()).isEqualTo("REF-9");
        assertThat(captor.getValue().getStatus()).isEqualTo("REFUND_INITIATED");
    }
}