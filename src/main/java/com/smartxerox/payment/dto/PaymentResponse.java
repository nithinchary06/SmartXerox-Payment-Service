package com.smartxerox.payment.dto;

import com.smartxerox.payment.enums.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
public record PaymentResponse(UUID paymentId, UUID orderId, BigDecimal amount, String currency,
                             String gateway, String gatewayPaymentId, PaymentStatus status,
                             String checkoutUrl, Instant createdAt, Instant updatedAt) {}
