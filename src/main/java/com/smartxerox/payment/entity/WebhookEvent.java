package com.smartxerox.payment.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "payment_webhook_events")
public class WebhookEvent {
    @Id @Column(name = "event_id", length = 100) private String eventId;
    @Column(nullable = false, length = 100) private String gatewayPaymentId;
    @Column(nullable = false, length = 50) private String eventType;
    @Column(nullable = false, updatable = false) private Instant receivedAt;
    @PrePersist void onCreate() { receivedAt = Instant.now(); }
    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public String getGatewayPaymentId() { return gatewayPaymentId; }
    public void setGatewayPaymentId(String gatewayPaymentId) { this.gatewayPaymentId = gatewayPaymentId; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public Instant getReceivedAt() { return receivedAt; }
}
