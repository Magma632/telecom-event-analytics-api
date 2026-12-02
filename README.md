# Telecom Event Analytics API

A small Spring Boot service for ingesting and querying synthetic mobile network events. It demonstrates a REST API, PostgreSQL schema design, idempotent writes, time-window aggregation, input validation, integration tests, and containerized local development.

All sample data is synthetic. This is a portfolio project and has no connection to Jio systems or customer data.
The demo has no authentication and is not intended to receive real subscriber data or be exposed as a production service.

## Run it

Requirements: Docker Compose.

~~~bash
docker compose up --build
~~~

The dashboard is served at http://localhost:8080. The database starts first, and Flyway creates the schema when the app connects. Health is available at http://localhost:8080/actuator/health.

Open the dashboard and choose **Load sample data** to populate it with the included synthetic events. Set the network node and time window, then apply the filters to inspect metrics and recent activity.

To stop the services, use `docker compose down`. To also remove the local database volume, use `docker compose down -v`.

The compose file uses local development credentials. Set `POSTGRES_PASSWORD` in your environment before starting if you need a different local password. Do not use the sample credentials for a public deployment.

## Deploy on Vercel

Vercel deploys the Spring Boot API and dashboard together from the root `Dockerfile`. The container is stateless, so connect it to a managed PostgreSQL database; Vercel does not run the Compose database as a persistent service. The `vercel.json` file selects Vercel's container runtime.

1. Import this GitHub repository into Vercel and use the **Hobby** plan for a personal demo.
2. Create a managed PostgreSQL database, such as a Neon Free project, and connect it to the Vercel project. The Neon integration supplies `PGHOST`, `POSTGRES_DATABASE`, `POSTGRES_USER`, and `POSTGRES_PASSWORD`.
3. In Vercel, add these environment variables for Production:

   | Variable | Value |
   | --- | --- |
   | `DB_SSLMODE` | `require` |
   | `DB_POOL_SIZE` | `2` |

   The app builds its JDBC URL from the Neon variables. Keep database credentials in Vercel; never commit them to this repository. Vercel supplies `PORT`, which Spring Boot uses automatically. For another PostgreSQL provider, set `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` instead.
4. Deploy the project. Flyway creates the database schema on startup, and the dashboard is available at the deployment's root URL.

This is a public portfolio demo with no authentication. Use only synthetic data; do not send real subscriber information or treat it as a production service. Check the hosting provider's usage limits before sharing the deployment widely.

## Ingest sample events

~~~bash
curl -X POST http://localhost:8080/api/v1/events \
  -H 'Content-Type: application/json' \
  --data-binary @sample-data/events.json
~~~

The response reports `submitted`, `inserted`, and `duplicates`. The client supplies a stable `eventId`; PostgreSQL's primary key and `ON CONFLICT DO NOTHING` make retries idempotent. A batch may contain up to 500 events.

Supported event types are `CONNECTION_SUCCESS`, `CONNECTION_FAILURE`, `LATENCY_SAMPLE`, and `DATA_USAGE`. A `LATENCY_SAMPLE` must include `latencyMs`; a `DATA_USAGE` event must include `bytesTransferred`. Values must be zero or greater.

## Query tower metrics

The query uses an inclusive start and exclusive end time. Times must include a timezone offset or `Z`.

~~~bash
curl 'http://localhost:8080/api/v1/metrics/towers/tower-north-01?from=2026-12-01T10:00:00Z&to=2026-12-01T11:00:00Z'
~~~

The response includes event, success, and failure counts, average latency for events that contain a latency value, and total bytes transferred.

## API

| Method | Path | Purpose |
| --- | --- | --- |
| `POST` | `/api/v1/events` | Validate and ingest a batch of events |
| `GET` | `/api/v1/metrics/towers/{towerId}?from={timestamp}&to={timestamp}` | Aggregate a tower's events within a time window |
| `GET` | `/api/v1/events?limit={1..100}&towerId={towerId}` | List the most recent events, optionally filtered by tower |
| `GET` | `/actuator/health` | Application and database health |

Errors use a JSON response with a timestamp, HTTP status, short error name, safe message, and request path. Database errors do not expose SQL details to clients.

## Design

~~~text
HTTP controller -> validation and service -> JDBC repository -> PostgreSQL
                                                       Flyway migration
~~~

- Event IDs are primary keys, so repeated delivery does not duplicate stored events.
- The batch size is bounded to keep a single request from taking unbounded work.
- Compound indexes support tower and event-type time-window queries.
- Aggregates are computed in PostgreSQL to avoid loading the full event history into the application.
- Database credentials and connection pool size can be supplied through environment variables.
- The container runs as a non-root user. The health endpoint is the only exposed Actuator endpoint.

## Run the tests

Requirements: JDK 21, Maven, and Docker (the integration tests start a temporary PostgreSQL container through Testcontainers).

~~~bash
mvn test
~~~

GitHub Actions runs `mvn verify` on pushes to `main` and on pull requests.

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/network_analytics` | JDBC connection URL |
| `DB_USERNAME` | `network_app` | Database user |
| `DB_PASSWORD` | `local-dev-only` | Local development password |
| `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER`, `PGPASSWORD`, `POSTGRES_DATABASE`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | — | Optional managed PostgreSQL connection variables |
| `DB_SSLMODE` | `disable` | PostgreSQL SSL mode; use `require` for Neon |
| `DB_POOL_SIZE` | `10` | Maximum JDBC pool size |
| `PORT` | `8080` | HTTP port |


