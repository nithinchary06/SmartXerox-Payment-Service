# SmartXerox Payment Service API

Base URL: http://localhost:8085/api/v1/payments

- POST / — initiate payment for an order
- GET /{paymentId} — token-protected payment status
- POST /{paymentId}/refund — admin-key protected refund initiation
- POST /webhooks/mock — signed mock gateway webhook
- GET /health — public health endpoint

The initial gateway is MOCK only; no real money is processed.
