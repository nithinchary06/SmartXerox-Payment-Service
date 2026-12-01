package com.smartxerox.payment.client;

import com.smartxerox.payment.dto.OrderPaymentInfo;
import com.smartxerox.payment.enums.PaymentStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class OrderClient {
    private final RestClient client;
    private final String adminKey;
    public OrderClient(@Value("${smartxerox.clients.order-url}") String baseUrl,
                      @Value("${smartxerox.clients.order-admin-key:}") String adminKey) {
        client = RestClient.builder().baseUrl(baseUrl).build(); this.adminKey = adminKey;
    }
    public OrderPaymentInfo getOrder(String orderId, String accessToken) {
        try { return client.get().uri("/api/v1/orders/{id}", orderId)
                .header("X-Order-Access-Token", accessToken).retrieve().body(OrderPaymentInfo.class); }
        catch (RestClientException e) { throw new PaymentExternalServiceException("Order service unavailable or order access failed", e); }
    }
    public void updatePayment(String orderId, PaymentStatus status) {
        try { client.patch().uri("/api/v1/orders/{id}/payment", orderId)
                .header("X-Order-Admin-Key", adminKey).body(java.util.Map.of("status", status.name()))
                .retrieve().toBodilessEntity(); }
        catch (RestClientException e) { throw new PaymentExternalServiceException("Unable to update order payment status", e); }
    }
}
