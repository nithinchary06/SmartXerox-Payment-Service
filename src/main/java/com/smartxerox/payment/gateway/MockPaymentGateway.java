package com.smartxerox.payment.gateway;

import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.UUID;

@Component
public class MockPaymentGateway implements PaymentGateway {
    @Override public String name() { return "MOCK"; }
    @Override public GatewayCheckout createCheckout(UUID paymentId, BigDecimal amount, String currency, String idempotencyKey) {
        String gatewayId = "MOCK-PAY-" + paymentId;
        return new GatewayCheckout(gatewayId, "https://mock-payments.invalid/checkout/" + paymentId);
    }
    @Override public GatewayRefund refund(String gatewayPaymentId, BigDecimal amount, String currency) {
        return new GatewayRefund("MOCK-REFUND-" + UUID.randomUUID());
    }
}
