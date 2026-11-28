# Prescription Refill & Pharmacy Sync

A backend system that reminds patients when a prescription is due for a refill, lets them request the
refill at their pharmacy, and tracks the fill from request to pickup. A planned search lets a traveller
find nearby pharmacies that have a medicine in stock.

Java 21, Spring Boot 3.3, MySQL 8, Flyway, JWT. Kafka, Redis and Azure are planned (see Roadmap).
All data is synthetic and Indian in flavour: Dolo 650, Glycomet, pharmacies in Mumbai, Delhi, Bengaluru,
Chennai and Hyderabad.

## Architecture

Separate Spring Boot services. Each service owns its own MySQL schema; no service reads another
service's tables and there are no cross-schema foreign keys. Services talk over REST, with Kafka events
planned to replace the direct calls.

| Service | Port | Responsibility |
|---|---|---|
| `patient-service` | 8081 | Register and login, patient profile, reminder preferences, insurance plans |
| `prescription-service` | 8082 | Prescriptions, medicine catalogue, prescribers, refill eligibility, next due date |
| `pharmacy-service` | 8083 | Refill requests, fill status tracking, pharmacy stock, stale-fill job |
| `refill-scheduler-service` | 8084 | Daily refill-due scan (in progress) |
| `notification-service` | 8085 | Reminder templates and delivery log (in progress) |
| `common-security` | n/a | Shared library: JWT issue and check, roles, `CurrentUser` |

## What it does today

- **Login and roles.** JWT (HS256). Roles PATIENT, PHARMACY, SERVICE, ADMIN. A patient sees only their
  own data, a pharmacy sees only prescriptions and fills of its own pharmacy.
- **Prescriptions.** A pharmacy writes a prescription; refills remaining and the next due date are
  tracked; eligibility is checked before any refill (cancelled, expired, no refills left, already requested).
- **Refill and fill tracking.** A patient requests a refill with an `Idempotency-Key`, so a retry never
  creates a second fill. The request always goes to the prescription's home pharmacy. The pharmacy moves
  the fill through `PENDING, IN_PROGRESS, READY_FOR_PICKUP, PICKED_UP` (or `OUT_OF_STOCK`, `FAILED`); only
  allowed moves pass, each move needs the version the caller saw (optimistic locking, 409 on a stale one)
  and each move is written to an append-only history. A unique index allows one open fill per prescription.
- **Resilience.** pharmacy-service calls prescription-service through a circuit breaker; when it is down
  the caller gets a clear 503 and nothing is half-saved. A scheduled job fails fills that sit untouched
  for 14 days and resumes reminders.
- **Stock.** Pharmacies set each medicine to In stock, Low or Out, with a version check.

## Run it locally

Needs JDK 21, Maven, MySQL 8.

1. Create the databases and users: `create-databases.sql` (use `reset-databases.sql` to start clean).
2. Set environment variables: `DB_PASSWORD` and `JWT_SECRET` (at least 32 characters, never commit it).
3. Start the services from your IDE or with `mvn -pl <service> spring-boot:run`.
4. Open Swagger, for example `http://localhost:8081/swagger-ui.html` (ports 8081 to 8085).

Flyway creates the tables and loads the demo data on first start. Demo login:
`rohan.mehta@demo.test` (patient) and `meera.kulkarni@demo.test` (pharmacy), both with the password
`Demo@12345` (demo data only).

`check-seed.sql` checks that the seed data loaded correctly.

## Tests

`mvn test` runs the unit tests for every module, including the status-move table, optimistic-version
checks, idempotent refill requests, the circuit breaker and the access rules.

## Roadmap

- Refill reminders: scheduler scan and notification delivery
- Kafka events with a transactional outbox, replacing the direct service calls
- Traveller search: a Redis-backed availability-service for in-stock medicines near a location
- API gateway, Testcontainers integration tests
- React frontend (patient dashboard and pharmacy console)
- Docker, CI and Azure deployment
