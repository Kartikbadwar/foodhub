# Architecture

```mermaid
flowchart LR
    UI[React app] -->|/api| GW[API Gateway<br/>JWT check]
    GW --> AUTH[auth-service]
    GW --> REST[restaurant-service]
    GW --> ORD[order-service]
    GW --> PAY[payment-service]
    GW --> NOTI[notification-service]
    ORD -->|HTTP + circuit breaker<br/>price quote| REST
    ORD -->|ORDER_*| K[(Kafka)]
    PAY -->|PAYMENT_*| K
    K --> PAY
    K --> ORD
    K --> NOTI
    GW -.-> EUR[Eureka]
    AUTH -.-> EUR
    REST -.-> EUR
    ORD -.-> EUR
    PAY -.-> EUR
    NOTI -.-> EUR
    CFG[Config Server] -.-> GW
    CFG -.-> AUTH
    CFG -.-> ORD
```
Each service owns its own PostgreSQL database. Solid lines are runtime calls, dotted lines are registration and configuration.

## Request path and trust
1. The browser calls `/api/v1/...` (nginx forwards to the gateway).
2. The gateway removes any `X-User-*` headers sent by the client, verifies the JWT, and adds `X-User-Id`, `X-User-Email`, `X-User-Role` and `X-Internal-Token`.
3. It looks the target service up in Eureka (`lb://order-service`) and forwards the request.
4. The service accepts it only with the right internal token and trusts the `X-User-*` headers. It never sees the JWT.
5. `/internal/**` (used by order-service to ask restaurant-service for prices) is not routed by the gateway at all.

## APIs (all under `/api/v1`, through the gateway)
| Service | Endpoint | Who |
|---|---|---|
| auth | `POST /auth/register` (role CUSTOMER or RESTAURANT_OWNER), `/auth/login`, `/auth/refresh`, `/auth/logout` | public |
| restaurant | `GET /restaurants?q=&city=`, `/restaurants/{id}`, `/restaurants/{id}/menu` | public |
| restaurant | `GET/POST /owner/restaurants`, `PUT /owner/restaurants/{id}`, `PATCH /owner/restaurants/{id}/open`, `POST /owner/restaurants/{id}/menu`, `PUT /owner/menu/{itemId}`, `PATCH /owner/menu/{itemId}/availability` | owner (own restaurants), admin |
| order | `POST /orders`, `GET /orders`, `GET /orders/{id}`, `POST /orders/{id}/cancel` | logged in |
| order | `GET /owner/orders`, `PATCH /owner/orders/{id}/status?status=PREPARING` | owner (own restaurants), admin |
| payment | `POST /payments`, `GET /payments/order/{orderId}` | logged in |
| notification | `GET /notifications` | logged in |

Order statuses: `PENDING_PAYMENT -> CONFIRMED -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED`, or `CANCELLED` (reasons: `PAYMENT_FAILED`, `PAYMENT_TIMEOUT`, `USER_CANCELLED`, `PAID_AFTER_CANCEL`).

## Kafka events (JSON, key = orderId, 3 partitions)
| Topic | Producer | Types | Consumers |
|---|---|---|---|
| `order-events` | order-service | ORDER_CREATED, ORDER_CONFIRMED, ORDER_CANCELLED (with `refundRequired`), ORDER_STATUS_CHANGED | payment-service, notification-service |
| `payment-events` | payment-service | PAYMENT_SUCCEEDED, PAYMENT_FAILED, PAYMENT_REFUNDED | order-service, notification-service |
| `<topic>.DLT` | error handler | messages that failed 3 retries | (inspect manually) |

Every event has a unique `eventId`. Because the key is the orderId, all events of one order go to the same partition and stay in order.

## Failure scenarios and what happens
| What goes wrong | Result |
|---|---|
| restaurant-service is down or slow | the circuit breaker times out (4 s), then opens; placing an order returns 503 quickly instead of hanging. Browsing and everything else keep working. |
| Kafka is down when an order is placed | the order and its outbox row are saved; the publisher keeps retrying and sends the event when Kafka returns. If the customer cannot pay before the 5-minute deadline the order is simply cancelled. |
| payment-service is down | events wait in Kafka; when it returns it processes them. Paying meanwhile returns an error. |
| the same Kafka message arrives twice | every consumer checks the current status or the event id, so nothing happens twice |
| the customer pays at the exact moment the order times out | payment succeeds after the cancel; order-service sees PAYMENT_SUCCEEDED on a CANCELLED order and publishes ORDER_CANCELLED with `refundRequired`, so payment-service refunds it |
| a message cannot be processed (bug, bad data) | retried 3 times, then moved to the `.DLT` topic so it does not block the queue |
| the client retries a payment request | the idempotency key returns the first result, no double charge |
| someone calls a service directly, or fakes `X-User-Role` | rejected: no internal token, and the gateway strips client identity headers |
