package com.smartxerox.payment.dto;

import java.math.BigDecimal;
import java.util.UUID;
public record RefundResponse(UUID paymentId, UUID orderId, BigDecimal amount, String gatewayRefundId, String status) {}
