# SmartXerox Payment Service API

Base URL: `http://localhost:8085/api/v1/payments`

## Initiate payment
`POST /` — public, but requires the order's tracking access token.

```json
{
  "orderId": "00000000-0000-0000-0000-000000000001",
  "orderAccessToken": "token-returned-by-order-service",
  "idempotencyKey": "unique-client-payment-attempt-key"
}
```

Payment amount and currency are fetched from Order Service. The client cannot set them. Repeating a request with the same key and matching order/token returns the same payment. Reusing the key for another order is rejected.

## Payment status
`GET /{paymentId}` — requires `X-Order-Access-Token` matching the order token.

## Internal payment lookup
`GET /internal/order/{orderId}` — requires `X-Payment-Admin-Key`; service-to-service only.

## Refund
`POST /{paymentId}/refund` — requires `X-Payment-Admin-Key`. Only VERIFIED payments can be refunded. The service marks refund pending and updates Order Service.

## Mock gateway webhook
`POST /webhooks/mock` with raw JSON and HMAC-SHA256 hex signature in `X-Gateway-Signature`.

Payload:
```json
{
  "eventId": "evt-unique-123",
  "paymentId": "MOCK-PAY-...",
  "eventType": "payment.succeeded"
}
```
Supported event types: payment.succeeded, payment.failed, refund.succeeded. Event IDs are deduplicated. Invalid signatures are rejected. Webhook payloads are limited to 64 KiB.

## Health
`GET /health` — public.

## Gateway limitation
The MOCK gateway creates placeholder checkout URLs and test identifiers only. No card details or real payments are handled. Razorpay/other live provider integration remains pending.
