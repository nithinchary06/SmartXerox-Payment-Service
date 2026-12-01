# SmartXerox Payment Service

Payment orchestration microservice with provider abstraction, webhook signature verification, idempotency, and refund state tracking.

## Stack
Java 17 · Spring Boot 3.4.5 · Maven · MySQL · H2 tests

## Safety
The initial implementation uses a MOCK gateway only. It does not collect card data or process real money. Real payment-provider integration must be implemented and security-reviewed before production.

## Features
- Order verification through Order Service
- Backend-derived amount and currency (client cannot provide amount)
- Idempotent payment initiation
- Token-protected payment status lookup
- HMAC-SHA256 signed webhook verification
- Event-idempotent webhook processing
- Payment success/failure state updates to Order Service
- Refund initiation and refund-webhook tracking
- Mock provider checkout and refund

## Run
Create smartxerox_payment_db, configure .env.example, then:

    mvn spring-boot:run

## API
See docs/API.md.

## Tests

    mvn clean verify
