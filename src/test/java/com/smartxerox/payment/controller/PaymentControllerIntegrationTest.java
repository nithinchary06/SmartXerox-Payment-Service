package com.smartxerox.payment.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartxerox.payment.client.OrderClient;
import com.smartxerox.payment.dto.CreatePaymentRequest;
import com.smartxerox.payment.dto.CreatePaymentResponse;
import com.smartxerox.payment.dto.OrderPaymentInfo;
import com.smartxerox.payment.dto.OrderPaymentInfo.QuoteInfo;
import com.smartxerox.payment.gateway.GatewayCheckout;
import com.smartxerox.payment.gateway.GatewayRefund;
import com.smartxerox.payment.gateway.PaymentGateway;
import com.smartxerox.payment.service.WebhookSignatureVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import java.math.BigDecimal;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentControllerIntegrationTest {
    private static final String ORDER_TOKEN = "order-access-secret";
    private static final String ADMIN_KEY = "test-payment-key";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired WebhookSignatureVerifier verifier;
    @MockitoBean OrderClient orderClient;
    @MockitoBean PaymentGateway gateway;

    @BeforeEach
    void setUp() {
        when(gateway.name()).thenReturn("MOCK");
        when(gateway.createCheckout(any(), any(), anyString(), anyString()))
                .thenAnswer(i -> new GatewayCheckout("GW-" + i.getArgument(0), "https://mock-checkout.invalid/" + i.getArgument(0)));
        when(gateway.refund(anyString(), any(), anyString())).thenReturn(new GatewayRefund("REF-TEST-1"));
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void initiatesPaymentAndIdempotentRetryReturnsSamePayment() throws Exception {
        UUID orderId = UUID.randomUUID(); stubOrder(orderId, "AWAITING_PAYMENT");
        CreatePaymentRequest request = request(orderId, "idem-123");
        String body = mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.payment.status").value("PENDING"))
                .andExpect(jsonPath("$.payment.amount").value(4.72))
                .andExpect(jsonPath("$.payment.checkoutUrl").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        CreatePaymentResponse first = mapper.readValue(body, CreatePaymentResponse.class);
        CreatePaymentResponse second = mapper.readValue(mvc.perform(post("/api/v1/payments")
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(request)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), CreatePaymentResponse.class);
        assertEquals(first.payment().paymentId(), second.payment().paymentId());
        verify(gateway, times(1)).createCheckout(any(), any(), anyString(), anyString());
        verify(orderClient, times(1)).getOrder(orderId.toString(), ORDER_TOKEN);
    }

    @Test
    void idempotencyKeyCannotBeReusedForAnotherOrder() throws Exception {
        UUID order1 = UUID.randomUUID(); UUID order2 = UUID.randomUUID();
        stubOrder(order1, "AWAITING_PAYMENT"); stubOrder(order2, "AWAITING_PAYMENT");
        createPayment(request(order1, "same-key"));
        mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(request(order2, "same-key"))))
                .andExpect(status().isConflict());
    }

    @Test
    void internalPaymentLookupRequiresAdminKey() throws Exception {
        UUID orderId = UUID.randomUUID(); stubOrder(orderId, "AWAITING_PAYMENT");
        CreatePaymentResponse created = createPayment(request(orderId, "internal-lookup"));
        mvc.perform(get("/api/v1/payments/internal/order/" + orderId)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/payments/internal/order/" + orderId).header("X-Payment-Admin-Key", ADMIN_KEY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paymentId").value(created.payment().paymentId().toString()));
    }

    @Test
    void paymentTrackingRequiresMatchingOrderToken() throws Exception {
        UUID orderId = UUID.randomUUID(); stubOrder(orderId, "AWAITING_PAYMENT");
        CreatePaymentResponse created = createPayment(request(orderId, "track-key"));
        String id = created.payment().paymentId().toString();
        mvc.perform(get("/api/v1/payments/" + id).header("X-Order-Access-Token", "wrong"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/payments/" + id).header("X-Order-Access-Token", ORDER_TOKEN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void idempotentRetryRequiresOriginalOrderAccessToken() throws Exception {
        UUID orderId = UUID.randomUUID(); stubOrder(orderId, "AWAITING_PAYMENT");
        createPayment(request(orderId, "token-key"));
        CreatePaymentRequest wrongToken = new CreatePaymentRequest(orderId, "wrong-token", "token-key");
        mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(wrongToken)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void gatewayFailureReturnsBadGateway() throws Exception {
        UUID orderId = UUID.randomUUID(); stubOrder(orderId, "AWAITING_PAYMENT");
        doThrow(new RuntimeException("provider unavailable")).when(gateway)
                .createCheckout(any(), any(), anyString(), anyString());
        mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(request(orderId, "gateway-error"))))
                .andExpect(status().isBadGateway());
    }

    @Test
    void failedPaymentWebhookUpdatesOrderAndRepeatedStatusIsIdempotent() throws Exception {
        UUID orderId = UUID.randomUUID(); stubOrder(orderId, "AWAITING_PAYMENT");
        CreatePaymentResponse created = createPayment(request(orderId, "failed-key"));
        String raw = webhook(created.payment().gatewayPaymentId(), "evt-failed-1", "payment.failed");
        mvc.perform(post("/api/v1/payments/webhooks/mock").header("X-Gateway-Signature", verifier.sign(raw))
                .contentType(MediaType.APPLICATION_JSON).content(raw))
                .andExpect(status().isOk()).andExpect(jsonPath("$.processed").value(true));
        String duplicateState = webhook(created.payment().gatewayPaymentId(), "evt-failed-2", "payment.failed");
        mvc.perform(post("/api/v1/payments/webhooks/mock").header("X-Gateway-Signature", verifier.sign(duplicateState))
                .contentType(MediaType.APPLICATION_JSON).content(duplicateState))
                .andExpect(status().isOk()).andExpect(jsonPath("$.processed").value(false));
        verify(orderClient, times(1)).updatePayment(orderId.toString(), com.smartxerox.payment.enums.PaymentStatus.FAILED);
    }

    @Test
    void paymentCannotBeInitiatedForAlreadyPaidOrder() throws Exception {
        UUID orderId = UUID.randomUUID(); stubOrder(orderId, "PAID");
        mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(request(orderId, "paid-order"))))
                .andExpect(status().isConflict());
        verify(gateway, never()).createCheckout(any(), any(), anyString(), anyString());
    }

    @Test
    void signedSuccessWebhookVerifiesPaymentAndIsIdempotent() throws Exception {
        UUID orderId = UUID.randomUUID(); stubOrder(orderId, "AWAITING_PAYMENT");
        CreatePaymentResponse created = createPayment(request(orderId, "webhook-key"));
        String raw = webhook(created.payment().gatewayPaymentId(), "evt-success-1", "payment.succeeded");
        String signature = verifier.sign(raw);
        mvc.perform(post("/api/v1/payments/webhooks/mock").header("X-Gateway-Signature", signature)
                .contentType(MediaType.APPLICATION_JSON).content(raw))
                .andExpect(status().isOk()).andExpect(jsonPath("$.processed").value(true));
        mvc.perform(post("/api/v1/payments/webhooks/mock").header("X-Gateway-Signature", signature)
                .contentType(MediaType.APPLICATION_JSON).content(raw))
                .andExpect(status().isOk()).andExpect(jsonPath("$.processed").value(false));
        verify(orderClient, times(1)).updatePayment(orderId.toString(), com.smartxerox.payment.enums.PaymentStatus.VERIFIED);
        mvc.perform(get("/api/v1/payments/" + created.payment().paymentId()).header("X-Order-Access-Token", ORDER_TOKEN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("VERIFIED"));
    }

    @Test
    void invalidWebhookSignatureIsRejected() throws Exception {
        String raw = webhook("GW-unknown", "evt-bad", "payment.succeeded");
        mvc.perform(post("/api/v1/payments/webhooks/mock").header("X-Gateway-Signature", "bad")
                .contentType(MediaType.APPLICATION_JSON).content(raw))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refundRequiresAdminAndUpdatesOrderPaymentState() throws Exception {
        UUID orderId = UUID.randomUUID(); stubOrder(orderId, "AWAITING_PAYMENT");
        CreatePaymentResponse created = createPayment(request(orderId, "refund-key"));
        succeed(created.payment().gatewayPaymentId(), orderId);
        String id = created.payment().paymentId().toString();
        mvc.perform(post("/api/v1/payments/" + id + "/refund")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/payments/" + id + "/refund").header("X-Payment-Admin-Key", ADMIN_KEY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REFUND_PENDING"));
        verify(gateway).refund(created.payment().gatewayPaymentId(), new BigDecimal("4.72"), "INR");
        verify(orderClient).updatePayment(orderId.toString(), com.smartxerox.payment.enums.PaymentStatus.REFUND_PENDING);
    }

    @Test
    void refundWebhookCompletesRefundState() throws Exception {
        UUID orderId = UUID.randomUUID(); stubOrder(orderId, "AWAITING_PAYMENT");
        CreatePaymentResponse created = createPayment(request(orderId, "refund-webhook-key"));
        succeed(created.payment().gatewayPaymentId(), orderId);
        mvc.perform(post("/api/v1/payments/" + created.payment().paymentId() + "/refund")
                .header("X-Payment-Admin-Key", ADMIN_KEY)).andExpect(status().isOk());
        String raw = webhook(created.payment().gatewayPaymentId(), "evt-refund-1", "refund.succeeded");
        mvc.perform(post("/api/v1/payments/webhooks/mock").header("X-Gateway-Signature", verifier.sign(raw))
                .contentType(MediaType.APPLICATION_JSON).content(raw))
                .andExpect(status().isOk()).andExpect(jsonPath("$.processed").value(true));
        mvc.perform(get("/api/v1/payments/" + created.payment().paymentId()).header("X-Order-Access-Token", ORDER_TOKEN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REFUNDED"));
    }

    private void stubOrder(UUID orderId, String status) {
        when(orderClient.getOrder(orderId.toString(), ORDER_TOKEN)).thenReturn(new OrderPaymentInfo(orderId, status,
                status.equals("AWAITING_PAYMENT") ? com.smartxerox.payment.enums.PaymentStatus.PENDING : com.smartxerox.payment.enums.PaymentStatus.VERIFIED,
                new QuoteInfo("INR", new BigDecimal("4.72"))));
    }

    private CreatePaymentRequest request(UUID orderId, String key) { return new CreatePaymentRequest(orderId, ORDER_TOKEN, key); }
    private CreatePaymentResponse createPayment(CreatePaymentRequest request) throws Exception {
        String body = mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(request))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return mapper.readValue(body, CreatePaymentResponse.class);
    }
    private String webhook(String paymentId, String eventId, String type) {
        return "{\"eventId\":\"" + eventId + "\",\"paymentId\":\"" + paymentId + "\",\"eventType\":\"" + type + "\"}";
    }
    private void succeed(String gatewayId, UUID orderId) throws Exception {
        String raw = webhook(gatewayId, "evt-success-" + gatewayId, "payment.succeeded");
        mvc.perform(post("/api/v1/payments/webhooks/mock").header("X-Gateway-Signature", verifier.sign(raw))
                .contentType(MediaType.APPLICATION_JSON).content(raw)).andExpect(status().isOk());
    }
}
