package com.smartxerox.payment.dto;

import jakarta.validation.constraints.NotBlank;
public record GatewayWebhookPayload(@NotBlank String eventId, @NotBlank String paymentId,
                                   @NotBlank String eventType) {}
