package com.smartxerox.payment.repository;

import com.smartxerox.payment.entity.PaymentRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<PaymentRecord, UUID> {
    Optional<PaymentRecord> findByIdempotencyKey(String idempotencyKey);
    Optional<PaymentRecord> findByGatewayPaymentId(String gatewayPaymentId);
    Optional<PaymentRecord> findFirstByOrderIdOrderByCreatedAtDesc(java.util.UUID orderId);
}
