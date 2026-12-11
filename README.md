# Waypoint • Microservice delivery planning

A Vite and React TypeScript client served by a Java 21 Spring Boot application with PostgreSQL. The same-origin HTTP API lives under /api. This is a working development build.

## Start locally

Install Docker with Compose v2. From the repository root run

```sh
docker compose up --build
```

Open http://localhost:3000. Compose binds to the loopback interface and defaults to an isolated demonstration with editable sample data. Data persists in the planner-data volume. Stop with `docker compose down`. Do not expose demo mode to untrusted users.

Use the project switcher at the top to create projects. In the example, click a colored Gantt bar to update a phase or expand its service for exact dates. The Plan tab allows a scenario comparison and baseline submission. PMO approves submitted plans. The Documents tab requires evidence for each mandatory item, approval by its named reviewer and PMO confirmation of coverage. The PMO tab tracks exceptions independently of acknowledgments and closure evidence.

The demo defaults to Alex Morgan (PMO). Use the account button to simulate Jordan Lee (PM), Priya Shah (Owner) or a Leadership reader. Sample evidence links are placeholders. Notifications remain in preview mode.

## Build without Docker

Use Node 22.12+ or 24, Maven 3.9, Java 21 and PostgreSQL 16. Provide an empty database with a user that can create tables. The frontend emits compiled assets into Maven's target directory. Run any Maven clean before building the frontend.

```sh
(cd web && npm ci && npm run build)
mvn package
export DB_URL=jdbc:postgresql://localhost:5432/planner DB_USER=planner
# Set DB_PASSWORD in the shell if the server needs one.
DEMO=true java -jar target/delivery-planner-1.0.0.jar
```

To work on the frontend separately use `cd web && npm run dev` with the backend on port 3000. For non-demo use set DEMO=false and supply PLANNER_ACCOUNTS as a JSON object keyed by exact login name. Each value has a role (PMO, PM, Leadership or Owner) and a password. Keep this development credential map out of version control. No accounts are supplied by default. Use a separate database from demo data. Replace this basic session login with organization-managed OIDC, add rate limiting and deploy behind TLS before production. PMO and Leadership see the portfolio. PMs manage their own projects. Explicit members, service owners and document assignees have project visibility. Names used for assignments must match account names.

## Data and scheduling

PostgreSQL holds one JSONB aggregate per project plus append-only revision snapshots and an email outbox. The earlier logical ERD describes domain concepts. This implementation groups those concepts into three physical tables instead of the proposed 27 normalized tables. Project mutations take a row lock and check the client revision. History includes previous values, approved snapshots, actor and time. This storage pattern is intended for small portfolios. Establish migrations, retention, backups, access reviews and a load test before rollout.

The scheduler walks dependencies in service order. Each service runs phases in sequence. Independent services can overlap. A shared named resource has eight hours per working day within one project, with earlier services receiving priority. Blank manual resource keys indicate independent capacity. Weekly hours spread across five weekdays. Weekends and project holiday dates are excluded. A successor starts on the next available workday. One role per phase is supported. Split work into more phases as needed. Missing capacity beyond the five-year planning horizon yields an unavailable forecast. A blocker flag alone does not estimate its duration. Adjust effort or allocation to model it. Date cutoffs use project-local end of day. All required service finishes drive the forecast. Documentation gates control closure separately.

## Integration configuration

PLANISWARE_URL is a read-only HTTPS endpoint template containing the literal placeholder {project}. The application URL-encodes the external project reference and uses PLANISWARE_TOKEN as a bearer token. Configure the external ID under Plan and unique work IDs in service phases. Map your tenant's API to this expected adapter response before connecting it. It has not been verified against a live tenant.

```json
{"allocations":[
  {"workId":"WORK-1-2","resource":"qa-a","date":"2027-01-11","hours":4},
  {"workId":"WORK-1-2","resource":"qa-a","date":"2027-01-12","percent":50,"dayHours":8}
]}
```

Provide one consolidated row per work ID and date with 0–8 hours. Leave and holidays must be reflected in the feed. Imports replace the dated snapshot, including unmapped phases which show gaps. Duplicate days and request failures retain prior data. The server checks projects every minute by default (CHECK_MS), imports hourly and flags data older than 24 hours. PMO may force a refresh. No write-back occurs.

For email set DEMO=false, APP_URL, SMTP_HOST, SMTP_PORT, SMTP_FROM, SMTP_USER and SMTP_PASSWORD. STARTTLS and authentication default to enabled. Use a restricted sender and approved PMO recipients. Missing host or demo mode produces preview records only. A missed start, finish or mandatory document approval creates an exception and one initial notice per active episode. An overdue unresolved recovery action generates a daily reminder. Delivery retries every five minutes up to five attempts. The outbox shows the result. SMTP acceptance cannot guarantee inbox delivery.

## Checks

`mvn test` runs the scheduling and approval tests. To reproduce additional integration checks, use a disposable database and run the following from the repository root after building.

```sh
export DB_URL=jdbc:postgresql://localhost:5432/planner_test
DEMO=true PORT=3101 PLANISWARE_URL='http://localhost:3102/{project}' java -jar target/delivery-planner-1.0.0.jar
```

In a second shell run `python tests/workflows.py` and `python tests/browser.py`. The latter uses Python Playwright and /usr/bin/chromium. The first includes a local simulated allocation endpoint. Stop the test server and run `python tests/mail.py` with the same DB_URL and credentials exported. This starts its own application and loopback SMTP receiver. The scripts create test records.

## Requirement coverage

| Requirements | Where to find them |
| --- | --- |
| UR01–06 | Project switcher, Services, Plan, baseline versions and history |
| UR07–09 | Planisware import, phase allocation details and capacity warnings |
| UR10–12 | Gantt, forecast variance and single-phase capacity scenarios |
| UR13–16 | Phase progress, recovery actions, overdue trend and outbox |
| UR17–18 | Portfolio, charts, revision history, CSV and browser print to PDF |
| UR19 | Required and optional checklist, evidence links, reviews and completion checks |
