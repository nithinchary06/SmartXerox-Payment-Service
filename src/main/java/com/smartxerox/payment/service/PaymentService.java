package com.smartxerox.payment.service;

import com.smartxerox.payment.client.OrderClient;
import com.smartxerox.payment.client.PaymentExternalServiceException;
import com.smartxerox.payment.dto.*;
import com.smartxerox.payment.entity.PaymentRecord;
import com.smartxerox.payment.entity.WebhookEvent;
import com.smartxerox.payment.enums.PaymentStatus;
import com.smartxerox.payment.gateway.GatewayCheckout;
import com.smartxerox.payment.gateway.GatewayRefund;
import com.smartxerox.payment.gateway.PaymentGateway;
import com.smartxerox.payment.repository.PaymentRepository;
import com.smartxerox.payment.repository.WebhookEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

@Service
@Transactional
public class PaymentService {
    private final PaymentRepository payments;
    private final WebhookEventRepository events;
    private final OrderClient orders;
    private final PaymentGateway gateway;

    public PaymentService(PaymentRepository payments, WebhookEventRepository events, OrderClient orders, PaymentGateway gateway) {
        this.payments = payments; this.events = events; this.orders = orders; this.gateway = gateway;
    }

    public CreatePaymentResponse create(CreatePaymentRequest request) {
        var existing = payments.findByIdempotencyKey(request.idempotencyKey());
        if (existing.isPresent()) {
            PaymentRecord record = existing.get();
            if (!record.getOrderId().equals(request.orderId())) throw new PaymentConflictException("Idempotency key is already used for another order");
            if (!MessageDigest.isEqual(record.getAccessTokenHash().getBytes(StandardCharsets.UTF_8), hash(request.orderAccessToken()).getBytes(StandardCharsets.UTF_8)))
                throw new PaymentAccessException("Order access token does not match the existing payment");
            return new CreatePaymentResponse(toResponse(record));
        }
        OrderPaymentInfo order = orders.getOrder(request.orderId().toString(), request.orderAccessToken());
        if (order == null || !request.orderId().equals(order.orderId()) || order.quote() == null
                || order.quote().total() == null || order.quote().currency() == null) {
            throw new PaymentExternalServiceException("Order service returned incomplete payment data", null);
        }
        if (!"AWAITING_PAYMENT".equals(order.status()) || order.paymentStatus() != PaymentStatus.PENDING) {
            throw new PaymentConflictException("Order is not awaiting payment");
        }
        if (order.quote().total().signum() <= 0) throw new PaymentInvalidException("Order total must be greater than zero");
        UUID paymentId = UUID.randomUUID();
        GatewayCheckout checkout;
        try { checkout = gateway.createCheckout(paymentId, order.quote().total(), order.quote().currency(), request.idempotencyKey()); }
        catch (RuntimeException e) { throw new PaymentExternalServiceException("Payment gateway could not create checkout", e); }
        PaymentRecord record = new PaymentRecord();
        record.setId(paymentId);
        record.setOrderId(request.orderId());
        record.setAmount(order.quote().total());
        record.setCurrency(order.quote().currency());
        record.setGatewayName(gateway.name());
        record.setGatewayPaymentId(checkout.gatewayPaymentId());
        record.setCheckoutUrl(checkout.checkoutUrl());
        record.setIdempotencyKey(request.idempotencyKey());
        record.setAccessTokenHash(hash(request.orderAccessToken()));
        record.setStatus(PaymentStatus.PENDING);
        return new CreatePaymentResponse(toResponse(payments.save(record)));
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(UUID paymentId, String orderAccessToken) {
        PaymentRecord record = find(paymentId);
        if (orderAccessToken == null || orderAccessToken.isBlank() || !MessageDigest.isEqual(
                record.getAccessTokenHash().getBytes(StandardCharsets.UTF_8), hash(orderAccessToken).getBytes(StandardCharsets.UTF_8))) {
            throw new PaymentAccessException("Valid order access token required");
        }
        return toResponse(record);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getByOrder(UUID orderId, String orderAccessToken) {
        PaymentRecord record = payments.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found for order"));
        if (orderAccessToken == null || orderAccessToken.isBlank() || !MessageDigest.isEqual(
                record.getAccessTokenHash().getBytes(StandardCharsets.UTF_8), hash(orderAccessToken).getBytes(StandardCharsets.UTF_8)))
            throw new PaymentAccessException("Valid order access token required");
        return toResponse(record);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getByOrderInternal(UUID orderId) {
        return payments.findFirstByOrderIdOrderByCreatedAtDesc(orderId).map(this::toResponse)
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found for order"));
    }

    public RefundResponse refund(UUID paymentId) {
        PaymentRecord record = find(paymentId);
        if (record.getStatus() != PaymentStatus.VERIFIED) throw new PaymentConflictException("Only verified payments can be refunded");
        GatewayRefund refund;
        try { refund = gateway.refund(record.getGatewayPaymentId(), record.getAmount(), record.getCurrency()); }
        catch (RuntimeException e) { throw new PaymentExternalServiceException("Payment gateway refund failed", e); }
        record.setGatewayRefundId(refund.gatewayRefundId());
        record.setStatus(PaymentStatus.REFUND_PENDING);
        payments.save(record);
        orders.updatePayment(record.getOrderId().toString(), PaymentStatus.REFUND_PENDING);
        return new RefundResponse(record.getId(), record.getOrderId(), record.getAmount(), refund.gatewayRefundId(), record.getStatus().name());
    }

    public boolean processWebhook(GatewayWebhookPayload payload) {
        if (payload == null || payload.eventId() == null || payload.eventId().isBlank() || payload.eventId().length() > 100
                || payload.paymentId() == null || payload.paymentId().isBlank() || payload.paymentId().length() > 100
                || payload.eventType() == null || payload.eventType().isBlank()) throw new PaymentInvalidException("Invalid webhook payload");
        if (events.existsById(payload.eventId())) return false;
        PaymentRecord record = payments.findByGatewayPaymentId(payload.paymentId())
                .orElseThrow(() -> new PaymentNotFoundException("Payment not found"));
        PaymentStatus next = switch (payload.eventType()) {
            case "payment.succeeded" -> PaymentStatus.VERIFIED;
            case "payment.failed" -> PaymentStatus.FAILED;
            case "refund.succeeded" -> PaymentStatus.REFUNDED;
            default -> throw new PaymentInvalidException("Unsupported webhook event type");
        };
        boolean duplicateState = record.getStatus() == next;
        boolean valid = (record.getStatus() == PaymentStatus.PENDING && (next == PaymentStatus.VERIFIED || next == PaymentStatus.FAILED))
                || (record.getStatus() == PaymentStatus.FAILED && next == PaymentStatus.VERIFIED)
                || (record.getStatus() == PaymentStatus.REFUND_PENDING && next == PaymentStatus.REFUNDED)
                || duplicateState;
        if (!valid) throw new PaymentConflictException("Webhook event conflicts with payment state");
        WebhookEvent event = new WebhookEvent();
        event.setEventId(payload.eventId()); event.setGatewayPaymentId(payload.paymentId()); event.setEventType(payload.eventType());
        events.save(event);
        if (duplicateState) return false;
        record.setStatus(next);
        payments.save(record);
        orders.updatePayment(record.getOrderId().toString(), next);
        return true;
    }

    private PaymentRecord find(UUID id) { return payments.findById(id).orElseThrow(() -> new PaymentNotFoundException("Payment not found")); }
    private String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException("SHA-256 unavailable", e); }
    }
    private PaymentResponse toResponse(PaymentRecord p) {
        return new PaymentResponse(p.getId(), p.getOrderId(), p.getAmount(), p.getCurrency(), p.getGatewayName(),
                p.getGatewayPaymentId(), p.getStatus(), p.getCheckoutUrl(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
