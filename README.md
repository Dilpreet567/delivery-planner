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

## Layers and transactions

The Java packages live under src/main/java/plan.

| Package | Responsibility |
| --- | --- |
| controller | HTTP routes, session lookup, request binding and API errors |
| service | Permissions, project changes, phase and document workflows, scheduling jobs and mail dispatch |
| domain | Forecasting, dependencies, validation and access rules |
| persistence | Load a project for reading or locking and append an immutable revision |
| persistence/entity | Hibernate mappings for projects, history, composite revision keys and notices |
| persistence/repository | Spring Data JPA queries, pessimistic project locks, history projections and PostgreSQL outbox operations |
| integration | Planisware HTTP client and validation of allocation snapshots |
| config | PlannerConstants holds shared rules and defaults. PlannerSettings binds deployment settings from application.properties |
| bootstrap | Seed sample data only when demo mode is enabled and the store is empty |

Controllers delegate to services. Services own transaction boundaries. A command locks one project, checks the submitted revision, then writes the snapshot and related notices atomically. A scenario returns a detached calculation. The mail worker locks a batch with SKIP LOCKED and Hibernate flushes its status changes on commit. The frontend shares scheduling and display defaults in web/constants.ts.

## Flyway migrations

Docker Compose provisions the PostgreSQL database. For a standalone installation supply an existing empty database and a user with schema DDL permissions. Flyway runs before Hibernate. V1 creates the three application tables and queue index. V2 adds foreign keys and lookup indexes. Hibernate validates the schema and does not generate tables. Do not modify applied migrations. Add the next version under src/main/resources/db/migration.

**Upgrading a pre-Flyway database** — Back up the existing planner database and verify DB_URL points to the intended planner schema containing projects, history and notices. For the first startup only, set ADOPT_LEGACY_SCHEMA=true. For Compose use `ADOPT_LEGACY_SCHEMA=true docker compose up --build`. The version 0 baseline allows V1 to retain existing tables and V2 to validate references. Resolve any orphaned rows if validation fails. Once migration succeeds, unset the flag and recreate the application with `docker compose up -d`. The flag is off by default to avoid adopting unrelated nonempty schemas. Fresh deployments need no flag.

## Data and scheduling

PostgreSQL holds one JSONB aggregate per project plus append-only revision snapshots and an email outbox. The earlier logical ERD describes domain concepts. This implementation groups those concepts into three physical tables instead of the proposed 27 normalized tables. Project mutations take a row lock and check the client revision. History includes previous values, approved snapshots, actor and time. This storage pattern is intended for small portfolios. Establish retention, backups, access reviews and a load test before rollout.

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

Run `PLANNER_TEST_URL=jdbc:postgresql://localhost:5432/planner_test mvn test` with a disposable PostgreSQL database and DB_USER / DB_PASSWORD set. This runs an additional integration test for Flyway, Hibernate JSONB persistence, revision history and notice deduplication. The test transaction rolls back its data, while migrations remain. Without PLANNER_TEST_URL the database test is skipped. Use `python tests/revisions.py` against the isolated demo test server below to test concurrent edits and stale writes.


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

## Mock Planisware API

With DEMO=true and PLANISWARE_URL unset, the Spring Boot server exposes synthetic data using Waypoint's allocation adapter contract. No tenant credentials are needed. These fixture routes do not replicate a specific vendor API version. They return 404 outside this mode.

1. Open Customer onboarding, then Plan. Use the PMO demo account.
2. Under Planisware allocations select a scenario and choose Sync now. The first sync sets the sample external project ID ONBOARDING. The same importer, schedule engine and audit history used by configured feeds run against the local HTTP response.
3. Return to Overview to see the forecast. Click a phase to inspect dated allocations. Use manual capacity to remove the imported slots and stop mock refreshes. Sync again to restart.

| GET endpoint | Response |
| --- | --- |
| /api/mock/planisware/projects | Project ID and scenario keys |
| /api/mock/planisware/projects/ONBOARDING/work | 24 service and phase mappings with resource keys |
| /api/mock/planisware/projects/ONBOARDING/allocations?scenario=standard&start=2027-01-04 | 12 weeks of weekday hours or percentages, starting on the supplied date. Defaults to today in UTC. |

The standard scenario supplies Payments verification with 20 hours per week. Reduced supplies 10. Recovery restores full capacity for Payments and Account gateway verification. Missing omits WORK-2-2 so a required forecast becomes unavailable. Duplicate returns a repeated work day and outage returns HTTP 503. Both failures retain the last good snapshot. Query keys are standard, reduced, recovery, missing, duplicate and outage. Unknown projects return 404 and unknown scenarios return 400. The selected scenario persists across hourly refreshes until changed or reset. Use a separate database for live work. Never use real allocation credentials for this mock.

For the integration regression test launch the built JAR on port 3101 with DEMO=true, PLANISWARE_URL unset and an empty disposable PostgreSQL database. Run `python tests/mock_planisware.py` against the freshly seeded project. The test changes the demo schedule and restores manual planning.
