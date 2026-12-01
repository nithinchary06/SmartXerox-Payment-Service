package com.smartxerox.payment.gateway;

import java.math.BigDecimal;
import java.util.UUID;
public interface PaymentGateway {
    String name();
    GatewayCheckout createCheckout(UUID paymentId, BigDecimal amount, String currency, String idempotencyKey);
    GatewayRefund refund(String gatewayPaymentId, BigDecimal amount, String currency);
}
