# iso8583-ingest

[![CI](https://github.com/Tigerwds/Iso8583Ingest/actions/workflows/ci.yml/badge.svg)](https://github.com/Tigerwds/Iso8583Ingest/actions/workflows/ci.yml)

A Spring Boot service that accepts ISO 8583 card authorization messages over HTTP, parses them,
stores them in Oracle with the card number masked, and publishes an event for each one to Kafka
through a **transactional outbox**.

It is a learning and portfolio project: small enough to read in an evening, but built the way a
payments backend would be, with real infrastructure in the tests.

**Stack:** Java 21 · Spring Boot 4.1 · Spring Data JPA / Hibernate 7 · Oracle Database 23ai Free ·
Flyway · Apache Kafka (KRaft) · Jackson 3 · JUnit 6 · Testcontainers · Docker Compose

## How it works

```text
POST /messages {"message": "0220..."}
        │
        ▼
MessageController ──▶ MessageIngestService.ingest()          @Transactional
                        │ 1. Iso8583Parser: MTI, bitmap, fields
                        │ 2. mask the PAN (field 2)
                        │ 3. insert auth_message + auth_message_field
                        │ 4. OutboxWriter: insert outbox_event (JSON payload)
                        └─ commit: both rows, or neither
                                        │
            scheduler thread ───────────┘
                        │
OutboxRelay (every 1 s) │ read unsent events, oldest first
                        │ send to Kafka topic auth-messages, wait for the ack
                        │ set sent_at
                        ▼
                  auth-messages  (key = message id, headers eventId + eventType)

OutboxCleanup (every 1 h): delete events sent more than 7 days ago
```

### Why an outbox

Writing to the database and then sending to Kafka are two separate systems, and no transaction
covers both. Whichever goes second can fail after the first has succeeded, leaving a stored
message with no event, or an event for a message that was rolled back.

The outbox avoids that dual write: the event is written to an `outbox_event` table **in the same
database transaction** as the message, so both commit or neither does. A background relay then
copies committed events to Kafka. If Kafka is down, ingest still succeeds and events wait in the
table until it is back.

### Design decisions

| Decision | Reason |
|---|---|
| `OutboxWriter.append` is `@Transactional(propagation = MANDATORY)` | it joins the caller's transaction and throws if there is none, so an event can never be committed apart from its data |
| Relay waits for the broker's acknowledgement before setting `sent_at` | marking first would lose the event if the send then failed |
| Delivery is **at-least-once** | a crash between the ack and the `sent_at` commit resends the event; consumers deduplicate on the `eventId` header |
| Kafka key = message id | all events about one message land on the same partition, in order |
| Relay stops the batch at the first failed send | later events must not overtake a failed one; everything unsent is retried on the next run |
| Read and mark in separate short transactions | no database connection is held while waiting on Kafka |
| PAN masked before it is stored, published or returned | first 6 and last 4 digits kept for 13+ digit numbers (PCI DSS), last 4 for shorter ones. The service returns only the stored, masked view, so the full number can't leak back through the API |
| HTTP response and Kafka event are separate records | the API and the event are separate contracts that can change independently |
| Flyway owns the schema; Hibernate only validates it | schema changes are versioned SQL files, and a mismatch with the entities fails at startup |
| `Clock` injected everywhere | tests fix the time and can assert exact timestamps |

## Running it locally

Requires Docker Desktop (running) and JDK 21. The Maven wrapper downloads Maven.

```powershell
# Oracle and Kafka; --wait returns once Oracle is healthy (first start takes a few minutes)
docker compose up -d --wait

# The app on http://localhost:8080. Flyway creates the tables on first start.
.\mvnw spring-boot:run
```

Send a message (MTI 0220 with fields 2, 3, 4, 11 and 39, using the Visa test card number):

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/messages -ContentType 'application/json' -Body '{"message":"0220702000000200000016411111111111111100000000000001000000012300"}'
```

```bash
curl -X POST http://localhost:8080/messages -H 'Content-Type: application/json' \
  -d '{"message":"0220702000000200000016411111111111111100000000000001000000012300"}'
```

The response is the stored message, with the card number masked:

```json
{"id":952,"mti":"0220","receivedAt":"2026-12-20T12:45:49.325656Z","fields":{"2":"411111******1111","3":"000000","4":"000000010000","11":"000123","39":"00"}}
```

A malformed message returns `400` with an RFC 7807 problem body and stores nothing.

See the event on Kafka:

```powershell
docker exec iso8583-kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic auth-messages --from-beginning --property print.key=true --property print.headers=true --timeout-ms 5000
```

```text
eventId:1,eventType:AuthMessageReceived   952   {"messageId":952,"mti":"0220","receivedAt":"...","fields":{"2":"411111******1111","3":"000000","4":"000000010000","11":"000123","39":"00"}}
```

(The `TimeoutException` printed after it is just `--timeout-ms` ending the consumer.)

Look at the tables:

```powershell
docker exec iso8583-oracle bash -c "echo 'select id, aggregate_id, event_type, sent_at from outbox_event order by id;' | sqlplus -s iso8583/iso8583@localhost/FREEPDB1"
```

Optional Kafka web UI on http://localhost:8081: `docker compose --profile tools up -d`.
Stop with `docker compose down` (data kept) or `docker compose down -v` (data wiped).

## Tests

```powershell
.\mvnw test
```

54 tests. Docker must be running: the integration tests start their own Oracle and Kafka with
Testcontainers and ignore `docker-compose.yml`.

| Area | What is covered |
|---|---|
| Parser | MTI, bitmap, fixed and variable-length fields, field order, malformed input |
| Mapper | PAN masking rules (parameterized), entity mapping |
| Controller | response shape, the card number never returned in full, request validation, `400` problem responses (`@WebMvcTest`, service mocked) |
| Ingest | message stored with masked PAN; exactly one outbox event with the exact JSON payload; a malformed message stores neither |
| Outbox | `append` outside a transaction is rejected; the relay publishes to real Kafka with the right key and headers, marks the event sent and never sends it twice; a failed send stops the batch; cleanup deletes only rows sent before the retention period |

Testcontainers reuse is optional: with `testcontainers.reuse.enable=true` in
`~/.testcontainers.properties`, the Oracle container survives between runs and the suite starts
in seconds instead of minutes.

## Configuration

`src/main/resources/application.yaml`, overridable with environment variables:

| Setting | Default | Environment variable |
|---|---|---|
| Oracle JDBC URL | `jdbc:oracle:thin:@localhost:1521/FREEPDB1` | `ORACLE_URL` |
| Oracle user / password | `iso8583` / `iso8583` | `ORACLE_USER` / `ORACLE_PASSWORD` |
| Kafka bootstrap servers | `localhost:29092` | `KAFKA_SERVERS` |
| `app.outbox.topic` | `auth-messages` | `APP_OUTBOX_TOPIC` |
| `app.outbox.partitions` | `3` (used only when the topic is created) | |
| `app.outbox.relay.enabled` / `poll-interval` / `batch-size` / `send-timeout` | `true` / `1s` / `100` / `10s` | |
| `app.outbox.cleanup.enabled` / `retention` / `interval` | `true` / `7d` / `1h` | |

The credentials are local development defaults for the Docker Compose stack, not secrets.

## Project layout

```text
src/main/java/dev/rdac/iso8583/
  api/          REST controller and error handling
  parser/       ISO 8583 parsing: MTI, bitmap, field definitions
  persistence/  JPA entity, repository, mapping and PAN masking
  ingest/       the transactional ingest service and the event it publishes
  outbox/       outbox entity, writer, relay, cleanup and their settings
  config/       shared beans (Clock)
src/main/resources/db/migration/   Flyway migrations
docker-compose.yml                 local Oracle, Kafka and Kafka UI
```

## Known limits

- **One instance.** The relay reads unsent rows without locking, so two instances would publish
  the same events. Several would need `SELECT ... FOR UPDATE SKIP LOCKED` or a leader.
- **Cleanup is a single delete.** A very large backlog would want chunked deletes or a table
  partitioned by date.
- **Supported fields** are the ones in `FieldRegistry` (2, 3, 4, 7, 11, 12, 13, 32, 37, 39, 41,
  42, 49, 55), ASCII encoding and a primary bitmap only.
- Plain-text Kafka and local credentials: a development setup, not a hardened deployment.

## License

[MIT](LICENSE)
