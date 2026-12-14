# FoodHub: Food Ordering Platform (Spring Boot microservices + React)

Order food from restaurants. Behind a simple UI there are **9 Spring Boot modules** that talk through REST and Kafka:
service discovery, central configuration, an API gateway, and an event-driven order flow (Saga) with compensation.

```
frontend/             React 19 + Vite, served by nginx (proxies /api to the gateway)
common/               shared code: events, JWT helper, internal auth filter, error handling, transactional outbox
discovery-server/     Eureka service registry                          :8761
config-server/        Spring Cloud Config Server (shared-config/)      :8888
api-gateway/          Spring Cloud Gateway: routing + JWT validation   :8080
auth-service/         register, login, tokens                          :8081   auth_db
restaurant-service/   restaurants, menus, price quote                  :8082   restaurant_db
order-service/        orders, Saga (order side), circuit breaker       :8083   order_db
payment-service/      payments, Saga (payment side), refunds           :8084   payment_db
notification-service/ events -> notifications                          :8085   notification_db
```
Infrastructure: PostgreSQL (one database per service), Kafka (KRaft), Zipkin. Architecture diagram: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Run everything (Docker)
Needs Docker with about 4 GB of free memory (12 containers).
```bash
cp .env.example .env          # then change the secrets
docker compose up -d --build  # first build takes several minutes
```
| What | URL |
|---|---|
| App | http://localhost:3000 |
| API (through the gateway) | http://localhost:8080/api/v1/... |
| Eureka dashboard (who is registered) | http://localhost:8761 |
| Zipkin (traces of one request across services) | http://localhost:9411 |

Demo logins when `SEED_DEMO_DATA=true`: restaurant owner `owner@food.com` / `Owner@12345` (owns 3 demo restaurants), admin from `.env`. Register a normal customer in the UI.

**Check the whole platform works** (needs `curl` and `python3`):
```bash
scripts/smoke-test.sh
```
It registers users, creates a restaurant, places orders, pays (twice with the same key), and verifies the Saga: confirmation, compensation after a declined payment, a refund after cancelling a paid order, notifications, and the security rules.

Stop and wipe everything: `docker compose down -v`.

## Run locally for development
```bash
docker compose -f docker-compose.dev.yml up -d   # PostgreSQL, Kafka, Zipkin only
scripts/start-local.sh                           # builds, then starts all 8 Java apps (logs in logs/)
cd frontend && npm install && npm run dev        # http://localhost:5173
scripts/stop-local.sh
```

## The core flow (Saga, choreography)
```
Customer places order -> order-service saves it + ORDER_CREATED -> (Kafka) -> payment-service makes it payable
Customer pays          -> payment-service PAYMENT_SUCCEEDED      -> (Kafka) -> order-service: CONFIRMED
Payment declined       -> PAYMENT_FAILED                         -> order-service: CANCELLED   (compensation)
Not paid in 5 minutes  -> order-service cancels                  -> ORDER_CANCELLED -> payment closes the payable
Paid order cancelled   -> ORDER_CANCELLED(refund)                -> payment-service refunds   (compensation)
Every event also reaches notification-service, which stores a notification (the e-mail is simulated).
```

## Production practices included
- **Service discovery, central config, API gateway** (Eureka, Config Server, Spring Cloud Gateway); the JWT is checked once, at the gateway, which forwards the verified identity plus a shared internal token. Services reject calls without that token.
- **Transactional outbox:** a state change and its event are saved in one database transaction and sent to Kafka afterwards, so they cannot get out of sync.
- **Idempotency:** payment keys; Kafka consumers ignore duplicate events (status checks, unique event ids).
- **Resilience:** circuit breaker + timeout (Resilience4j) on order-service -> restaurant-service; Kafka retries then dead-letter topics.
- **Data ownership:** one PostgreSQL database per service, Flyway migrations per service, no shared tables.
- **Observability:** distributed tracing in Zipkin (including across Kafka), health probes, graceful shutdown.
- **Safety:** prod profile refuses to start with development secrets; non-root Docker image; secrets only in `.env`.
- **Tests:** unit tests for all business rules, gateway security tests, integration tests (real app and Flyway migrations on H2), plus `scripts/smoke-test.sh` for the real system.
- **CI:** GitHub Actions runs `mvn verify`, builds the frontend and the Docker images; the full end-to-end run is a manual workflow.

## Extras added
- Restaurant photos (optional link) and editing restaurants and menu items in the owner dashboard
- Veg / non-veg marks on menu items with a "Veg only" filter (owners set it per item)
- "Order again" button that rebuilds the cart from a past order with today's prices
- 404 page, footer, remembered delivery address
- Demo data now also has a non-veg restaurant (only added when the database has no restaurants yet)
- Restaurant search no longer sends `null` to PostgreSQL (it returned a 500 error)

## Measure your numbers
Run `python scripts/measure.py` (Python 3 only, no installs) with the platform running. It places 300 orders, checks that every declined payment cancels its order, and retries one payment 10 times to count duplicate charges. Write down what you really get.

## Troubleshooting
- `order-service` missing in Eureka or orders fail with 503: fixed by calling restaurant-service through a plain client (`APP_RESTAURANT_SERVICE_URL`) instead of a `@LoadBalanced` one, which broke Eureka registration.
- `container ... is unhealthy` or a service that never starts: run `docker compose ps`, then `docker compose logs <service> --tail 80` (for example `api-gateway`) and read the last error lines.
- Slow start or crashes with 12 containers: give Docker Desktop at least 4 GB of memory (Settings > Resources, or `.wslconfig` on Windows) and close other heavy programs.
- Start fresh after config changes: `docker compose down -v` and then `docker compose up -d --build`.

## Guides
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): diagram, every API, every event, failure scenarios
- [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md): how to get a live demo of a 12-container system

## Not included, to keep it simple
Real payment gateway, real e-mail sending, delivery partners, rate limiting at the gateway (needs Redis), Kubernetes, Testcontainers, schema registry, service-to-service mTLS.

## Testing
```
mvn clean verify
```
- Unit tests (Mockito), plus integration tests that start the real services on in-memory H2. No Docker needed.
- JaCoCo fails the build when a module is below 80% line coverage (plain data classes are excluded). Each module writes its report to `<module>/target/site/jacoco/index.html`.
