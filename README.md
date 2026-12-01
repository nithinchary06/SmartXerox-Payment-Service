# SmartXerox Payment Service

Payment orchestration microservice with provider abstraction, webhook signature verification, idempotency, and refund state tracking.

## Stack
Java 17 · Spring Boot 3.4.5 · Maven · MySQL · H2 tests

## Safety
The initial implementation uses a MOCK gateway only. It does not collect card data or process real money. A real gateway adapter requires credentials and explicit configuration.

## Run
Create smartxerox_payment_db, configure .env.example, then:

    mvn spring-boot:run

## API
See docs/API.md.

## Tests

    mvn clean verify
