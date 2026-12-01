package com.smartxerox.payment.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartxerox.payment.dto.CreatePaymentRequest;
import com.smartxerox.payment.dto.CreatePaymentResponse;
import com.smartxerox.payment.dto.GatewayWebhookPayload;
import com.smartxerox.payment.dto.PaymentResponse;
import com.smartxerox.payment.dto.RefundResponse;
import com.smartxerox.payment.service.PaymentService;
import com.smartxerox.payment.service.WebhookSignatureVerifier;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
    private final PaymentService service;
    private final WebhookSignatureVerifier verifier;
    private final ObjectMapper mapper;
    public PaymentController(PaymentService service, WebhookSignatureVerifier verifier, ObjectMapper mapper) {
        this.service = service; this.verifier = verifier; this.mapper = mapper;
    }

    @PostMapping
    public ResponseEntity<CreatePaymentResponse> create(@Valid @RequestBody CreatePaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping("/internal/order/{orderId}")
    public PaymentResponse getByOrderInternal(@PathVariable UUID orderId) { return service.getByOrderInternal(orderId); }

    @GetMapping("/order/{orderId}")
    public PaymentResponse getByOrder(@PathVariable UUID orderId,
            @RequestHeader(name = "X-Order-Access-Token", required = false) String token) {
        return service.getByOrder(orderId, token);
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse get(@PathVariable UUID paymentId,
            @RequestHeader(name = "X-Order-Access-Token", required = false) String token) {
        return service.get(paymentId, token);
    }

    @PostMapping("/{paymentId}/refund")
    public RefundResponse refund(@PathVariable UUID paymentId) { return service.refund(paymentId); }

    @PostMapping("/webhooks/mock")
    public ResponseEntity<Map<String, Object>> webhook(@RequestBody String rawBody,
            @RequestHeader(name = "X-Gateway-Signature", required = false) String signature) throws IOException {
        if (rawBody == null || rawBody.length() > 65536) return ResponseEntity.status(413).body(Map.of("accepted", false, "message", "Webhook payload too large"));
        if (!verifier.verify(rawBody, signature)) return ResponseEntity.status(401).body(Map.of("accepted", false, "message", "Invalid webhook signature"));
        GatewayWebhookPayload payload = mapper.readValue(rawBody, GatewayWebhookPayload.class);
        boolean processed = service.processWebhook(payload);
        return ResponseEntity.ok(Map.of("accepted", true, "processed", processed));
    }
}
