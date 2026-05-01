# SkyWatch API

SkyWatch API is a Spring Boot backend for monitoring flight fares over time.

## Quick Start

1. Step 1: copy .env.example to .env and fill in SKYWATCH_API_KEY and POSTGRES_PASSWORD
2. Step 2: docker compose up --build -d
3. Step 3: curl http://localhost:8080/actuator/health to verify it's up

API documentation is available at http://localhost:8080/swagger-ui.html when the app is running.

It is not a booking engine and it does not run a user-triggered live search flow. The product shape is a scheduled monitoring system:

- you register routes to watch
- a background poller checks a provider on a schedule
- snapshots are stored in PostgreSQL
- the latest value is cached in Redis
- alert rules are evaluated on new snapshots
- notifications are queued in an outbox and delivered by a worker

## Current Status

The project currently includes:

- Docker Compose for PostgreSQL, Redis, and the API
- Flyway-managed schema migrations
- routes API
- simple API-key user ownership for routes
- route pagination, pause, resume, delete, and active filtering
- scheduled price polling
- one-way and round-trip trip-watch windows
- PostgreSQL snapshot history
- Redis latest-price cache
- latest-price cache eviction when a route is deleted
- alert rules with cooldowns
- notification outbox with retries and Micrometer metrics
- webhook delivery and Resend email delivery
- OpenAPI and Swagger UI documentation
- GitHub Actions CI
- Travelpayouts provider integration
- Testcontainers integration tests for Postgres and Redis

Important: the default runtime still uses the stub price provider. Travelpayouts is integrated, but it is opt-in through environment variables.

## Demo

### Alert Email

This is the alert email SkyWatch sends after a matching trip watch is found and delivered through Resend:

<p align="center">
  <img src="docs/images/skywatch-alert-email.png" alt="SkyWatch alert email preview" width="900" />
</p>

## Architecture

```mermaid
flowchart LR
    U["User or Postman"] --> RC["RouteController"]
    U --> AC["AlertController"]
    U --> PC["PriceController"]

    RC --> US["UserService"]
    AC --> US
    PC --> US
    US --> UT["users table"]

    RC --> RS["RouteService"]
    RS --> R["routes table"]
    AC --> AS["AlertService"]
    AS --> RS
    AS --> AR["alert_rules table"]

    PC --> PP["PricingPoller (manual poll)"]
    PC --> REDIS["LatestPriceCache (Redis)"]
    PC --> PS["price_snapshots table"]
    PC --> RS
    S["Scheduler"] --> PP
    PP --> R
    PP --> PR["PriceProvider"]
    PR --> SRC["StubPriceProvider or TravelpayoutsPriceProvider"]
    PP --> PS
    PP --> REDIS
    PP --> AE["AlertEngine"]

    AE --> EV["alert_events table"]
    AE --> OB["notification_outbox table"]

    OW["OutboxWorker"] --> OB
    OW --> WH["WebhookSender"]
    OW --> EM["ResendEmailSender"]
    WH --> HOOK["External webhook"]
    EM --> MAIL["Email inbox"]
```

This is the high-level component map:

- controllers accept route, alert, and price requests
- `UserService` resolves the `X-API-Key` header into a user record for ownership checks
- `RouteService` owns trip-watch creation and lifecycle state
- `AlertService` creates alert rules after verifying the route belongs to the current user
- `PricingPoller` can run either from the scheduler or from `POST /routes/{routeId}/prices/poll`
- `PriceController` also reads latest prices from Redis and falls back to PostgreSQL snapshot history
- only active routes are polled
- matched alerts are written to the outbox, then delivered by channel-specific senders

## End-to-End Flow

```mermaid
sequenceDiagram
    participant User
    participant Security as ApiKeyFilter/UserService
    participant Scheduler
    participant Routes as RouteController/RouteService
    participant Alerts as AlertController/AlertService
    participant Prices as PriceController
    participant Poller as PricingPoller
    participant Provider as PriceProvider
    participant DB as PostgreSQL
    participant Cache as Redis
    participant Engine as AlertEngine
    participant Outbox as OutboxWorker
    participant Email as ResendEmailSender
    participant Webhook as WebhookSender

    User->>Security: send request with X-API-Key
    Security->>DB: find or create user by API-key hash

    User->>Routes: POST /routes
    Routes->>DB: save route watch with created_by user id

    User->>Alerts: POST /routes/{routeId}/alerts
    Alerts->>Routes: verify route ownership
    Alerts->>DB: save alert rule

    alt manual poll
        User->>Prices: POST /routes/{routeId}/prices/poll
        Prices->>Routes: verify route ownership
        Prices->>Poller: poll owned route
    else scheduled poll
        Scheduler->>Poller: fixed-delay poll tick
        Poller->>DB: load active routes
    end

    Poller->>Provider: fetch market snapshot
    Provider-->>Poller: provider offers
    Poller->>Poller: filter offers by route constraints
    Poller->>DB: save price snapshot
    Poller->>Cache: update latest_price:{routeId}
    Poller->>Engine: evaluate matching alerts
    Engine->>DB: load active alert rules
    Engine->>DB: save alert_events
    Engine->>DB: enqueue notification_outbox rows

    Outbox->>DB: claim pending deliveries
    alt email channel enabled
        Outbox->>Email: send email
        Email-->>Outbox: success or failure
    end
    alt webhook channel configured
        Outbox->>Webhook: send webhook
        Webhook-->>Outbox: success or failure
    end
    Outbox->>DB: mark SENT, retry later, or DEAD
```

## Main Components

- `routes`: stores monitored routes
- `pricing`: polls providers, persists snapshots, exposes price endpoints
- `alerts`: stores alert rules and emits alert events when thresholds are crossed
- `notifications`: delivers queued webhook and email notifications with retries
- `pricing/provider/travelpayouts`: real provider integration

## Data Model

Flyway migrations live under `src/main/resources/db/migration`.

Main tables:

- `users`
- `routes`
- `price_snapshots`
- `alert_rules`
- `alert_events`
- `notification_outbox`

Routes belong to a user record created automatically from the SHA-256 hash of the `X-API-Key` header on first use. The raw API key is not stored.

The outbox now supports multiple channels per alert event. A single matched alert can fan out to:

- `WEBHOOK`
- `EMAIL`

## API Surface

### Routes

- `POST /routes`
- `GET /routes`
- `GET /routes?active=true`
- `GET /routes?active=false`
- `GET /routes?page=0&size=20`
- `POST /routes/{routeId}/pause`
- `POST /routes/{routeId}/resume`
- `DELETE /routes/{routeId}`

`GET /routes` returns only routes owned by the API key user and uses a paginated response:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

The `page` query parameter defaults to `0`. The `size` query parameter defaults to `20` and is capped at `100`.

Create route request:

```json
{
  "origin": "TLV",
  "destination": "PAR",
  "cabinClass": "ECONOMY",
  "currency": "USD",
  "tripType": "ONE_WAY",
  "departureMonth": "2026-05",
  "departureDateFrom": "2026-05-10",
  "departureDateTo": "2026-05-20",
  "maxTransfers": 1
}
```

Route watches are trip-oriented. They can be either:

- `ONE_WAY`: an outbound date or outbound date window
- `ROUND_TRIP`: an outbound window, a return window, and an optional stay-length range

Exact dates are just 1-day windows:

- exact departure date: `departureDateFrom = departureDateTo`
- exact return date: `returnDateFrom = returnDateTo`
- exact stay length: `minStayDays = maxStayDays`

Round-trip example:

```json
{
  "origin": "TLV",
  "destination": "PAR",
  "cabinClass": "ECONOMY",
  "currency": "USD",
  "tripType": "ROUND_TRIP",
  "departureMonth": "2026-05",
  "departureDateFrom": "2026-05-18",
  "departureDateTo": "2026-05-20",
  "returnDateFrom": "2026-05-21",
  "returnDateTo": "2026-05-23",
  "minStayDays": 4,
  "maxStayDays": 4,
  "maxTransfers": 1
}
```

For a round-trip watch, SkyWatch only keeps provider-backed itineraries that satisfy all route constraints:

- departure date is within the departure window
- return date is within the return window
- stay length is within `minStayDays..maxStayDays`
- transfers are within `maxTransfers`

Provider queries are optimized for the route shape:

- exact one-way watches send an exact `departure_at=YYYY-MM-DD` query to Travelpayouts
- exact round-trip watches send exact `departure_at=YYYY-MM-DD` and `return_at=YYYY-MM-DD` queries to Travelpayouts
- flexible date windows use month-level provider queries and then apply exact filtering locally

Rules:

- `departureMonth` is optional. If you omit it, the API infers it from `departureDateFrom` or `departureDateTo`, or defaults to the configured month offset if no departure dates are provided.
- if you omit the departure date window, the route watches the full resolved month
- if you provide `departureMonth`, it must match the month of `departureDateFrom`
- `ONE_WAY` routes cannot include return windows or stay constraints
- `ROUND_TRIP` routes require both `returnDateFrom` and `returnDateTo`
- `minStayDays` and `maxStayDays` must be provided together
- if you omit `maxTransfers`, any transfer count is allowed

If you want an immediate first snapshot after creating a route, call:

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/routes/<route-id>/prices/poll" `
  -Method Post `
  -Headers @{ "X-API-Key" = $env:SKYWATCH_API_KEY }
# Unix/Mac equivalent
curl -X POST "http://localhost:8080/routes/<route-id>/prices/poll" \
  -H "X-API-Key: $SKYWATCH_API_KEY"
```

Route lifecycle endpoints let you control existing watches without mutating their trip constraints in place:

- `POST /routes/{routeId}/pause`: keeps the route and its history, but stops scheduled polling for that route
- `POST /routes/{routeId}/resume`: reactivates a paused route so the scheduler can pick it up again
- `DELETE /routes/{routeId}`: removes the route, its snapshots, its alert rules, and the Redis `latest_price:{routeId}` cache entry
- `GET /routes?active=true|false`: filters the route list by lifecycle state

Paused routes still exist in PostgreSQL and still show up in history lookups, but the scheduler skips them until they are resumed.

Pause, resume, and delete return `403 Forbidden` when the route belongs to another API key user.

### Alerts

- `POST /routes/{routeId}/alerts`
- `GET /routes/{routeId}/alerts`

Create alert request:

```json
{
  "targetPrice": 350,
  "currency": "USD",
  "cooldownMinutes": 60
}
```

Alert rules still define only the trigger condition. Delivery channels are configured globally:

- if `WEBHOOK_URL` is set, SkyWatch queues a webhook delivery
- if Resend is enabled and configured, SkyWatch also queues an email delivery

### Prices

- `GET /routes/{routeId}/prices/latest`
- `POST /routes/{routeId}/prices/poll`
- `GET /routes/{routeId}/prices?limit=50`
- `GET /routes/{routeId}/prices?limit=10&includeRaw=true`

`/prices/latest` returns a compact monitoring summary.

`/prices` returns readable history entries with:

- trip type
- the monitored departure month
- the watched departure and return windows
- the stay-length rule, if it is a round trip
- the stop cap
- the best known fare seen at that poll
- the top provider offers for that poll
- full Aviasales booking URLs for Travelpayouts-backed offers
- practical offer fields such as airports, outbound and return durations, return transfers, and stay days
- optional raw provider JSON only when `includeRaw=true`

When an alert fires, the notification payload now includes the matched itinerary details:

- route and trip type
- target price and matched price
- departure and return datetimes
- stay days
- transfers and return transfers
- outbound and return durations
- airline
- booking URL
- local itinerary times in the email layout

## Run Modes

### 1. Stub Provider Mode

This is the default and the easiest way to learn the system.

- no Travelpayouts token required
- provider returns synthetic offers
- polling, caching, alerts, and notifications all still work

Use this when:

- you want predictable local development
- you are testing routes/alerts/outbox behavior
- you are onboarding yourself to the project

### 2. Travelpayouts Mode

This uses the Travelpayouts Data API through the Travelpayouts provider package.

- enable it with `TRAVELPAYOUTS_ENABLED=true`
- provide `TRAVELPAYOUTS_API_TOKEN`
- optionally provide `TRAVELPAYOUTS_MARKET`
- exact-date watches use exact provider date parameters
- flexible windows use monthly provider snapshots and local route-constraint filtering

Use this when:

- you want real provider-backed fare snapshots
- you want to validate the integration end to end

Important: even in Travelpayouts mode, the app is still a scheduled fare-monitoring backend. It is not a live booking/search UI.

## Notification Channels

SkyWatch can deliver alert events through one or both of these channels:

- webhook
- email via Resend

The outbox worker sends every configured channel independently. If webhook succeeds but email fails, the email row is retried without losing the webhook delivery.

### Webhook only

Set:

```text
WEBHOOK_URL=http://host.docker.internal:8081/webhooks/skywatch
RESEND_ENABLED=false
```

### Email only

Set:

```text
WEBHOOK_URL=
RESEND_ENABLED=true
RESEND_API_KEY=your-resend-api-key
RESEND_FROM_EMAIL=alerts@your-domain.com
RESEND_FROM_NAME=SkyWatch
RESEND_TO_EMAIL=you@example.com
```

### Webhook and email together

Set both `WEBHOOK_URL` and the Resend variables. SkyWatch will queue one outbox row per channel.

## Local Development

### Prerequisites

- Java 21+
- Docker Desktop
- Maven Wrapper

### Authentication

Route-management requests require an `X-API-Key` header. Set `SKYWATCH_API_KEY` in your environment before starting the API.

```powershell
$env:SKYWATCH_API_KEY = "your-local-dev-key"
# Unix/Mac equivalent
export SKYWATCH_API_KEY="your-local-dev-key"
```

Pass the header with every request:

```powershell
Invoke-RestMethod `
  -Uri http://localhost:8080/routes `
  -Method Get `
  -Headers @{ "X-API-Key" = $env:SKYWATCH_API_KEY }
# Unix/Mac equivalent
curl -H "X-API-Key: $SKYWATCH_API_KEY" "http://localhost:8080/routes"
```

`/actuator/health`, `/swagger-ui/**`, and `/v3/api-docs/**` are exempt and do not require the header.

### Start Postgres and Redis

```powershell
docker compose up -d postgres redis
```

### Run the API with the stub provider

```powershell
$env:POSTGRES_PASSWORD = "change-me"
$env:WEBHOOK_URL = "http://localhost:8081/webhooks/skywatch"
./mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
# Unix/Mac equivalent
export POSTGRES_PASSWORD="change-me"
export WEBHOOK_URL="http://localhost:8081/webhooks/skywatch"
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

### Run the API with Travelpayouts

```powershell
$env:POSTGRES_PASSWORD = "change-me"
$env:WEBHOOK_URL = "http://localhost:8081/webhooks/skywatch"
$env:TRAVELPAYOUTS_ENABLED = "true"
$env:TRAVELPAYOUTS_API_TOKEN = "your-token"
$env:TRAVELPAYOUTS_MARKET = "us"
./mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
# Unix/Mac equivalent
export POSTGRES_PASSWORD="change-me"
export WEBHOOK_URL="http://localhost:8081/webhooks/skywatch"
export TRAVELPAYOUTS_ENABLED="true"
export TRAVELPAYOUTS_API_TOKEN="your-token"
export TRAVELPAYOUTS_MARKET="us"
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

### Run the API with Resend email alerts

```powershell
$env:POSTGRES_PASSWORD = "change-me"
$env:WEBHOOK_URL = ""
$env:RESEND_ENABLED = "true"
$env:RESEND_API_KEY = "your-resend-api-key"
$env:RESEND_FROM_EMAIL = "alerts@your-domain.com"
$env:RESEND_FROM_NAME = "SkyWatch"
$env:RESEND_TO_EMAIL = "you@example.com"
./mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
# Unix/Mac equivalent
export POSTGRES_PASSWORD="change-me"
export WEBHOOK_URL=""
export RESEND_ENABLED="true"
export RESEND_API_KEY="your-resend-api-key"
export RESEND_FROM_EMAIL="alerts@your-domain.com"
export RESEND_FROM_NAME="SkyWatch"
export RESEND_TO_EMAIL="you@example.com"
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

## Docker Compose

The `api` service passes Travelpayouts and notification configuration through to the container.

The Dockerfile uses a multi-stage build:

- the build stage uses the Maven wrapper to compile the Spring Boot JAR inside Docker
- the runtime stage copies that JAR into a smaller Java runtime image

Because of this, `docker compose up --build -d` does not require a prebuilt local `target/*.jar`.

### Example `.env`

Use `.env.example` as the template for your local `.env`.

### Run with the stub provider

```powershell
docker compose up --build -d
```

### Run with Travelpayouts

Set these values in `.env` first:

```text
TRAVELPAYOUTS_ENABLED=true
TRAVELPAYOUTS_API_TOKEN=your-token
TRAVELPAYOUTS_MARKET=us
RESEND_ENABLED=true
RESEND_API_KEY=your-resend-api-key
RESEND_FROM_EMAIL=alerts@your-domain.com
RESEND_TO_EMAIL=you@example.com
```

Then run:

```powershell
docker compose up --build -d
```

## First End-to-End Walkthrough

### 1. Check health

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
# Unix/Mac equivalent
curl http://localhost:8080/actuator/health
```

You should see `status: UP` plus `db` and `redis` health details.

### 2. Create a route

```powershell
$route = Invoke-RestMethod `
  -Uri http://localhost:8080/routes `
  -Method Post `
  -Headers @{ "X-API-Key" = $env:SKYWATCH_API_KEY } `
  -ContentType "application/json" `
  -Body '{"origin":"TLV","destination":"PAR","cabinClass":"ECONOMY","currency":"USD","tripType":"ROUND_TRIP","departureMonth":"2026-05","departureDateFrom":"2026-05-18","departureDateTo":"2026-05-20","returnDateFrom":"2026-05-21","returnDateTo":"2026-05-23","minStayDays":4,"maxStayDays":4,"maxTransfers":1}'

$route.id
# Unix/Mac equivalent
route_id=$(curl -s -X POST "http://localhost:8080/routes" \
  -H "X-API-Key: $SKYWATCH_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"origin":"TLV","destination":"PAR","cabinClass":"ECONOMY","currency":"USD","tripType":"ROUND_TRIP","departureMonth":"2026-05","departureDateFrom":"2026-05-18","departureDateTo":"2026-05-20","returnDateFrom":"2026-05-21","returnDateTo":"2026-05-23","minStayDays":4,"maxStayDays":4,"maxTransfers":1}' | jq -r '.id')
echo "$route_id"
```

### 3. Create an alert on that route

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/routes/$($route.id)/alerts" `
  -Method Post `
  -Headers @{ "X-API-Key" = $env:SKYWATCH_API_KEY } `
  -ContentType "application/json" `
  -Body '{"targetPrice":350,"currency":"USD","cooldownMinutes":60}'
# Unix/Mac equivalent
curl -X POST "http://localhost:8080/routes/$route_id/alerts" \
  -H "X-API-Key: $SKYWATCH_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{"targetPrice":350,"currency":"USD","cooldownMinutes":60}'
```

### 4. Wait for the poller

The poller runs every 6 hours by default. For local experimentation, you can temporarily shorten it with:

```powershell
$env:SKYWATCH_POLLING_FIXED_DELAY_MS = "60000"
# Unix/Mac equivalent
export SKYWATCH_POLLING_FIXED_DELAY_MS="60000"
```

If you do not want to wait, trigger a manual poll:

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/routes/$($route.id)/prices/poll" `
  -Method Post `
  -Headers @{ "X-API-Key" = $env:SKYWATCH_API_KEY }
# Unix/Mac equivalent
curl -X POST "http://localhost:8080/routes/$route_id/prices/poll" \
  -H "X-API-Key: $SKYWATCH_API_KEY"
```

### 5. Check the latest price

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/routes/$($route.id)/prices/latest" `
  -Headers @{ "X-API-Key" = $env:SKYWATCH_API_KEY }
# Unix/Mac equivalent
curl "http://localhost:8080/routes/$route_id/prices/latest" \
  -H "X-API-Key: $SKYWATCH_API_KEY"
```

Example shape:

```json
{
  "routeId": "....",
  "tripType": "ROUND_TRIP",
  "monitoredDepartureMonth": "2026-05",
  "departureDateFrom": "2026-05-18",
  "departureDateTo": "2026-05-20",
  "returnDateFrom": "2026-05-21",
  "returnDateTo": "2026-05-23",
  "minStayDays": 4,
  "maxStayDays": 4,
  "maxTransfers": 1,
  "provider": "travelpayouts",
  "bestKnownFare": 240,
  "currency": "USD",
  "observedAt": "2026-03-18T12:00:55Z"
}
```

### 6. Check historical snapshots

```powershell
Invoke-RestMethod `
  -Uri "http://localhost:8080/routes/$($route.id)/prices?limit=10" `
  -Headers @{ "X-API-Key" = $env:SKYWATCH_API_KEY }
# Unix/Mac equivalent
curl "http://localhost:8080/routes/$route_id/prices?limit=10" \
  -H "X-API-Key: $SKYWATCH_API_KEY"
```

Example shape:

```json
[
  {
    "snapshotId": 12,
    "routeId": "....",
    "tripType": "ROUND_TRIP",
    "monitoredDepartureMonth": "2026-05",
    "departureDateFrom": "2026-05-18",
    "departureDateTo": "2026-05-20",
    "returnDateFrom": "2026-05-21",
    "returnDateTo": "2026-05-23",
    "minStayDays": 4,
    "maxStayDays": 4,
    "maxTransfers": 1,
    "provider": "travelpayouts",
    "bestKnownFare": 240,
    "currency": "USD",
    "observedAt": "2026-03-18T12:00:55Z",
    "offerCount": 1,
    "topOffers": [
      {
        "price": 240,
        "currency": "USD",
        "departureAt": "2026-05-20T18:55:00+03:00",
        "returnAt": "2026-05-23T22:55:00+02:00",
        "transfers": 1,
        "returnTransfers": 1,
        "stayDays": 4,
        "airline": "W4",
        "originAirport": "TLV",
        "destinationAirport": "ORY",
        "outboundDurationMinutes": 880,
        "returnDurationMinutes": 1300,
        "expiresAt": null,
        "providerLinkPath": "/search/...",
        "bookingUrl": "https://www.aviasales.com/search/..."
      }
    ],
    "raw": null
  }
]
```

For Travelpayouts-backed offers, `bookingUrl` is a full Aviasales search URL built from the provider link path. These links are useful for opening the surfaced itinerary quickly, but provider inventory can expire or redirect if the exact cached fare is no longer available.

## How To Monitor The System

### Actuator

Useful endpoints:

- `GET /actuator/health`
- `GET /actuator/metrics`
- `GET /actuator/metrics/skywatch_notifications_sent_total`
- `GET /actuator/metrics/skywatch_notifications_failed_total`
- `GET /actuator/metrics/skywatch_notifications_dead_total`

### PostgreSQL

Inspect tables:

```powershell
docker exec skywatch-postgres psql -U skywatch -d skywatch -c "select * from routes;"
docker exec skywatch-postgres psql -U skywatch -d skywatch -c "select * from price_snapshots order by observed_at desc limit 10;"
docker exec skywatch-postgres psql -U skywatch -d skywatch -c "select * from alert_events order by created_at desc limit 10;"
docker exec skywatch-postgres psql -U skywatch -d skywatch -c "select id, status, attempts, next_attempt_at, sent_at from notification_outbox order by id desc limit 10;"
```

### Redis

Inspect latest-price cache entries:

```powershell
docker exec skywatch-redis redis-cli KEYS "latest_price:*"
docker exec skywatch-redis redis-cli GET "latest_price:<route-id>"
```

### Logs

Follow API logs:

```powershell
docker compose logs -f api
```

Things to watch for:

- `PricingPoller` activity
- `No matching fares available` messages when the provider returns offers that do not match the route constraints
- notification retry behavior from `OutboxWorker`
- channel-specific delivery rows in `notification_outbox`

## Testing

Run the whole test suite:

```powershell
./mvnw.cmd test
```

What this covers:

- unit tests for Travelpayouts property binding and client mapping
- provider tests
- poller tests
- smoke test using H2
- Testcontainers integration tests using real Postgres and Redis containers

If Docker is available, the Testcontainers suite will run automatically. If Docker is not available, those tests are skipped.

## What "Working Correctly" Looks Like

The project is behaving correctly when all of the following are true:

- `./mvnw.cmd test` passes
- `GET /actuator/health` returns `UP`
- creating a route works
- after polling, `price_snapshots` contains rows for the route
- Redis contains `latest_price:{routeId}`
- deleting a route removes its `latest_price:{routeId}` cache entry
- when an alert threshold is crossed, `alert_events` gets a new row
- `notification_outbox` moves from `PENDING` to `SENT` for each configured channel
- Swagger UI opens at `http://localhost:8080/swagger-ui.html`

## Current Limitations

- the app still uses scheduled polling as its core architecture
- Travelpayouts is integrated but not the default mode
- provider-backed offers are cached market fares, not guaranteed checkout quotes
- round-trip matching depends on provider-backed itineraries that already include both legs; the app does not invent combinations by stitching separate outbound and return fares together
- flexible date windows still depend on the candidate offers returned by the provider's monthly snapshot queries
- Resend email delivery still depends on your API key and a sender address/domain that Resend accepts for your account
- Notification delivery endpoints (webhook URL, email address) are configured globally via environment variables rather than per-user
- User authentication uses a simple API key model; production usage would warrant JWT with refresh tokens

## Recommended Daily Workflow

1. Start in stub mode and verify the end-to-end pipeline.
2. Switch to Travelpayouts mode only when you want real provider data.
3. Use Actuator, Postgres, Redis, and outbox status to debug behavior.
4. Run `./mvnw.cmd test` before pushing changes.
