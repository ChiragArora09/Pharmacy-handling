# Prescription Refill & Pharmacy Sync

A backend system that reminds patients when a prescription is due for a refill, lets them request the
refill at their pharmacy, and tracks the fill from request to pickup. A planned search lets a traveller
find nearby pharmacies that have a medicine in stock.

Java 21, Spring Boot 3.3, MySQL 8, Flyway, JWT, Kafka and Redis (Docker), Mailpit for test email. Azure deployment: see `deploy/azure/`.
All data is synthetic and Indian in flavour: Dolo 650, Glycomet, pharmacies in Mumbai, Delhi, Bengaluru,
Chennai and Hyderabad.

## Architecture

Separate Spring Boot services. Each service owns its own MySQL schema; no service reads another
service's tables and there are no cross-schema foreign keys. Services ask each other questions over REST and
tell each other what happened with Kafka events (a transactional outbox in pharmacy-service makes sure no
event is lost).

| Service | Port | Responsibility |
|---|---|---|
| `patient-service` | 8081 | Register and login, patient profile, reminder preferences, insurance plans |
| `prescription-service` | 8082 | Prescriptions, medicine catalogue, prescribers, refill eligibility, next due date |
| `pharmacy-service` | 8083 | Refill requests, fill status tracking, pharmacy stock, stale-fill job |
| `refill-scheduler-service` | 8084 | Daily scan for due refills (07:00 India time, or on demand): publishes a `refill.due` event for each, run log |
| `api-gateway` | 8080 | The single entry point: login token check, never exposes `/internal`, rate limits (refill requests, searches, logins) counted in Redis, a correlation id on every request, routes by path to the services |
| `availability-service` | 8086 | Nearby medicine search: keeps a Redis geo index filled from pharmacy and stock events, rebuilds it from Kafka when empty, answers by distance with open-now and last-confirmed |
| `notification-service` | 8085 | Reads `refill.due` and `fill.status-changed` events; reminder stages, message templates, repeat protection, real email through SMTP, delivery log and history |
| `common-security` | n/a | Shared library: JWT issue and check, roles, `CurrentUser` |
| `common-events` | n/a | Shared library: event envelope, the four topics, JSON codec, retry and dead-letter rule |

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
- **Cancel.** A patient can cancel a refill request until the pharmacy starts it; reminders resume.
- **Reminders.** Every day at 07:00 India time the scheduler asks prescription-service for the refills that are
  due and publishes one `refill.due` event for each. notification-service reads them, picks the stage (the patient's
  lead time before the due date, the due day, 3 days after), looks up the patient's contact and channels with a
  retrying call to patient-service, and sends each reminder once as an email: a unique dedupe key on the delivery log
  rejects a repeat. A patient with no usable contact gets one SKIPPED row. Each scan is logged, and an operator can run
  a scan for any date.
- **Events.** pharmacy-service saves every fill change (and every stock change) together with an outbox row in one
  transaction; a relay publishes the rows to Kafka and marks them sent, so a crash or a Kafka outage loses nothing.
  `fill.status-changed` is read by prescription-service (pause reminders when a refill is requested, resume when it
  fails or is cancelled, record the fill when it is picked up) and by notification-service (email when ready for
  pickup, out of stock or failed). Each consumer skips an event it has already seen. An event that keeps failing is
  copied to a dead-letter topic (`<topic>.DLT`) so it never blocks the ones behind it.
- **Gateway.** The web app calls only api-gateway (port 8080). It checks the login token, answers 404 for every
  `/internal` path, limits refill requests (5 per patient per hour), searches (30 per patient per minute) and logins
  (20 per address per minute) with counters in Redis, and gives each request a correlation id that appears in the
  logs of every service and in the events the request causes. Each service has a `/actuator/health` check.
- **Nearby search.** availability-service reads `pharmacy.updated` and `pharmacy.stock-updated` into a Redis geo index
  (one geo set per medicine, a hash per pharmacy). A search returns pharmacies by distance with open-now (in the
  pharmacy's time zone) and last-confirmed; stock not confirmed for 24 hours is shown as unconfirmed. Events with an
  older version are ignored. If Redis is empty the service says it is rebuilding and replays the Kafka topics.
- **Stock.** Pharmacies set each medicine to In stock, Low or Out, with a version check, one drug or up to 50 at once (all or nothing).
- **Medicine search.** Any logged-in person can ask which pharmacies within a distance (up to 50 km) of a point say a medicine is In stock or Low, nearest first, with the time each pharmacy last confirmed it. A pharmacy that says Out, or never said anything, is not listed.
- **Pharmacy directory.** List and search pharmacies by city, name or PIN code, see weekly hours and "open now" (worked out in the pharmacy's own time zone), or find the nearest ones to a latitude and longitude.
- **Patient dashboard data.** "Upcoming refills": each active prescription with days left, a state (overdue, due soon, upcoming, awaiting first fill) and whether a refill can be requested now.
- **Accounts.** Change password, update or remove an insurance policy, deactivate an account (the patient's reminders stop too), a queue summary by status for each pharmacy.
- **Renewals.** When a prescription has no refills left or has expired, the patient asks for a renewal. The pharmacy that holds it approves (a new prescription is written, copied from the old one) or declines with a reason. One pending request per prescription, enforced by a database index.
- **Service-to-service check.** Before a prescription is written, prescription-service asks patient-service whether the patient exists and is active, through a circuit breaker (503 and nothing saved when patient-service is down).
- **Pharmacy numbers.** Fills requested, picked up, failed and cancelled per day, with average hours to ready and to pickup; fills can be filtered by prescription.

- **Web app (separate repository, `prescription-refill-UI`).** Patients see each medicine as a blister strip that empties day by day, request or cancel a refill and watch it progress, find a medicine on a map of nearby pharmacies, ask for renewals and manage reminders and insurance. Pharmacies work a queue, write prescriptions, approve renewals, update stock and read daily numbers.

## Run it locally

Needs JDK 21, Maven, MySQL 8.

1. Create the databases and users: `create-databases.sql` (use `reset-databases.sql` to start clean).
   Start Kafka, Redis and the test mail inbox: `docker compose up -d` (needs Docker Desktop). Mailpit shows every email at http://localhost:8025, Kafka UI at http://localhost:8090.
2. Set environment variables: `DB_PASSWORD` and `JWT_SECRET` (at least 32 characters, never commit it).
3. Start the services from your IDE or with `mvn -pl <service> spring-boot:run`.
4. Open Swagger, for example `http://localhost:8081/swagger-ui.html` (ports 8081 to 8086; the web app uses the gateway on 8080).
5. Web app: it lives in its own repository, `prescription-refill-UI` (React, Vite). Start the services above, then follow that repository's README.

Flyway creates the tables and loads the demo data on first start. Demo login:
`rohan.mehta@demo.test` (patient) and `meera.kulkarni@demo.test` (pharmacy), both with the password
`Demo@12345` (demo data only).

`check-seed.sql` checks that the seed data loaded correctly.

## Run everything in Docker

One command starts MySQL, Kafka, Redis, Mailpit, the seven services and the web app. Only the gateway (8080) and the
web app (5173) are open to your computer; the services talk to each other on a private Docker network.

```
docker compose -f docker-compose.yml -f docker-compose.full.yml up -d --build
```

Needs `JWT_SECRET` and `DB_PASSWORD` (environment variables or a `.env` file, see `.env.example`) and the web app
repository next to this folder (or set `UI_PATH`). Then open http://localhost:5173 and run `.\scripts\smoke-test.ps1`.
One `Dockerfile` builds every service (`--build-arg MODULE=... PORT=...`); each image runs as a normal user and reports
its own health. Settings that differ between a laptop and Docker (database host, Kafka address, service addresses)
are environment variables with laptop defaults, so the same code runs in both.

## Tests

`mvn test` runs the unit tests for every module, including the status-move table, optimistic-version
checks, idempotent refill requests, the circuit breaker and the access rules.

`mvn verify` also runs the acceptance tests (`*IT.java`). They start real MySQL, Kafka and Redis in Docker
(Testcontainers) and throw them away afterwards. GitHub Actions (`.github/workflows/ci.yml`) runs `mvn verify`,
builds every Docker image and checks the compose files on each push. Docker Desktop must be running; without Docker they are skipped.
The seven checks: one open fill under 100 simultaneous taps, the outbox (nothing lost, nothing half-saved),
a repeated "picked up" event, an older stock event arriving late, a wiped Redis rebuilt from Kafka,
who may see which fill, and one reminder for a repeated scan.

## Deploy to Azure

One Linux VM runs the same Docker setup behind Caddy (free HTTPS). Scripts and compose file are in `deploy/azure/`;
the full guide is `STEP-8B.md`. Only ports 80 and 443 are open to the internet.

## Roadmap

- Next: monitoring, backups and a custom domain
