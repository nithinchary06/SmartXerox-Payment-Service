package com.smartxerox.payment.entity;

import com.smartxerox.payment.enums.PaymentStatus;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments", uniqueConstraints = {
        @UniqueConstraint(name = "uk_payment_idempotency_key", columnNames = "idempotency_key"),
        @UniqueConstraint(name = "uk_gateway_payment_id", columnNames = "gateway_payment_id")
})
public class PaymentRecord {
    @Id private UUID id;
    @Column(nullable = false) private UUID orderId;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal amount;
    @Column(nullable = false, length = 3) private String currency;
    @Column(nullable = false, length = 30) private String gatewayName;
    @Column(name = "gateway_payment_id", nullable = false, length = 100) private String gatewayPaymentId;
    @Column(name = "gateway_refund_id", length = 100) private String gatewayRefundId;
    @Column(name = "idempotency_key", nullable = false, length = 100) private String idempotencyKey;
    @Column(name = "access_token_hash", nullable = false, length = 64) private String accessTokenHash;
    @Column(name = "checkout_url", length = 500) private String checkoutUrl;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 24) private PaymentStatus status;
    @Column(nullable = false, updatable = false) private Instant createdAt;
    @Column(nullable = false) private Instant updatedAt;

    @PrePersist void createDates() { Instant now = Instant.now(); createdAt = now; updatedAt = now; }
    @PreUpdate void updateDate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; } public void setId(UUID id) { this.id = id; }
    public UUID getOrderId() { return orderId; } public void setOrderId(UUID orderId) { this.orderId = orderId; }
    public BigDecimal getAmount() { return amount; } public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; } public void setCurrency(String currency) { this.currency = currency; }
    public String getGatewayName() { return gatewayName; } public void setGatewayName(String gatewayName) { this.gatewayName = gatewayName; }
    public String getGatewayPaymentId() { return gatewayPaymentId; } public void setGatewayPaymentId(String value) { gatewayPaymentId = value; }
    public String getGatewayRefundId() { return gatewayRefundId; } public void setGatewayRefundId(String value) { gatewayRefundId = value; }
    public String getIdempotencyKey() { return idempotencyKey; } public void setIdempotencyKey(String value) { idempotencyKey = value; }
    public String getAccessTokenHash() { return accessTokenHash; } public void setAccessTokenHash(String value) { accessTokenHash = value; }
    public String getCheckoutUrl() { return checkoutUrl; } public void setCheckoutUrl(String checkoutUrl) { this.checkoutUrl = checkoutUrl; }
    public PaymentStatus getStatus() { return status; } public void setStatus(PaymentStatus status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; } public Instant getUpdatedAt() { return updatedAt; }
}
