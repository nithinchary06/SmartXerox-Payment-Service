package com.smartxerox.payment.dto;

import com.smartxerox.payment.enums.PaymentStatus;
import java.math.BigDecimal;
import java.util.UUID;
public record OrderPaymentInfo(UUID orderId, String status, PaymentStatus paymentStatus, QuoteInfo quote) {
    public record QuoteInfo(String currency, BigDecimal total) {}
}
