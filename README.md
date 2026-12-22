# ReliefOps

[![Build and test](https://github.com/ececanga/reliefops-portfolio/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/ececanga/reliefops-portfolio/actions/workflows/ci.yml)

ReliefOps is a personal Java project for incident coordination and relief-request tracking.
Create an incident such as a flood response, group its needs, and track requests through fulfillment
or cancellation. The modular monolith contains `incidents` and `requests` business packages,
with one Spring Boot application, PostgreSQL database, browser interface, and REST API.
Authentication is not implemented.

Portfolio release: **[v0.1.0](https://github.com/ececanga/reliefops-portfolio/releases/tag/v0.1.0)**.

![ReliefOps dashboard showing fictional aid requests in Türkiye](docs/images/dashboard.png)

The screenshot uses optional demo data; a fresh database starts empty.
Explore the [architecture and source links](docs/architecture.md),
[HTTP examples](docs/reliefops.http), or [local Swagger UI](http://localhost:8080/swagger-ui.html).

## Stack

- Java 21, Spring Boot 4.1.1, Spring MVC
- Spring Data JPA / Hibernate, PostgreSQL 17
- Flyway schema migrations and Jakarta Bean Validation
- Maven Wrapper, JUnit Jupiter, Mockito, Testcontainers
- Docker Compose for the local database; GitHub Actions for verification and JAR artifacts
- HTML, CSS, and JavaScript frontend served by Spring Boot (no separate frontend build)
- OpenAPI documentation and Swagger UI through springdoc-openapi

## Run locally

Install JDK 21 and Docker with Compose, and start the Docker daemon. Maven is supplied by the wrapper.
Initial setup needs network access to download dependencies and container images.
From the repository root:

```bash
docker compose up -d --wait postgres
./mvnw spring-boot:run
```

Open **http://localhost:8080/** for the request workspace.
The REST APIs are available at `/api/incidents` and `/api/requests` on the same server.
Ports 5432 (database) and 8080 (application) must be available.
Compose retains database contents in a named volume. Stop the database without deleting its data:

```bash
docker compose stop postgres
```

The defaults are local development credentials, not a production configuration:

| Environment variable | Default |
| --- | --- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/reliefops` |
| `SPRING_DATASOURCE_USERNAME` | `reliefops` |
| `SPRING_DATASOURCE_PASSWORD` | `reliefops` |

These variables configure the Java process. If changing database credentials, update the database
configuration to match. PostgreSQL's initialization variables apply when initializing an empty data directory.

Flyway applies the migration on startup. Hibernate validates the resulting schema;
it does not create or update tables. Open-in-View is disabled.

Alternatively, run `TestReliefopsApplication` in the IDE with the test classpath.
It supplies a temporary Testcontainers PostgreSQL database instead of the Compose database.

## Optional demo data

After starting the application once so Flyway creates the tables, load fictional examples into
the local Compose database:

```bash
docker compose exec -T postgres psql -U reliefops -d reliefops -v ON_ERROR_STOP=1 < scripts/demo-data.sql
```

Refresh the browser to see three incidents and nine linked requests covering all four statuses
and urgency levels. Every example is marked `[DEMO]`: fictional scenarios in Bafra (Samsun),
Yakutiye (Erzurum), and Antakya (Hatay), using real places and plausible local needs.
These are not reports of actual incidents or current aid requests.
The script runs in a transaction and uses fixed IDs: running it again does not duplicate records
or overwrite changes made through the interface. Existing personal records are preserved.
Demo data is optional and is not loaded by application startup or Flyway migrations.

## Browser interface

The responsive workspace uses the real REST API to:

- Create incidents and select one to view its requests and totals.
- Browse incident cards and use the built-in getting-started guide.
- Associate new requests with an incident, or leave them ungrouped.
- Display totals for all, open, in-progress, fulfilled, and cancelled requests.
- Search request descriptions and locations across every page; combine incident, status, and urgency filters.
- Clear filters in one click, change page size, and paginate through the newest requests.
- Create requests with field validation and server-side error messages.
- Open fresh request details, copy the request ID, and progress or cancel a request.
- Confirm cancellation and refresh the current state after a concurrent-update conflict.

Loading, empty, failed-connection, and closed-request states are included. Dates use the browser's
local timezone. A fresh database starts empty unless you load the optional demo data above.
Unsaved form inputs are held only while the page remains open.

The frontend files are in `src/main/resources/static/`: `index.html`, `styles.css`, and `app.js`.
Spring Boot packages and serves them with the API at the same origin, so no Node.js installation,
separate frontend server, or CORS configuration is needed. Native HTML dialogs provide keyboard focus
containment and Escape handling. Request text is rendered as text rather than interpreted as HTML.

Choose **New incident**, enter a title and location, then choose **New request**. The selected
incident is preselected in the request form. The incident filter scopes both the board and totals;
the status filter further narrows the board. **View all incidents** clears the incident filter.
Incident titles appear beside requests and in their details. Existing ungrouped requests remain visible
when viewing all incidents. Incidents currently support creation and viewing, with no edit/delete lifecycle.

Search updates after a short typing pause or when you choose **Search**. The totals always describe
the selected incident (or all incidents), while search, status, and urgency narrow the request board.
Choose **Clear filters** to return to all requests. New request forms prefill the selected incident's
location when the location field is empty, and details explain the next status action.
The incident cards show up to six recent incidents, retaining the selected incident; the Incident
filter includes every incident. A [mobile preview](docs/images/mobile.png) shows the responsive layout.

## API

With the application running, open [Swagger UI](http://localhost:8080/swagger-ui.html)
to browse the endpoints, schemas, validation constraints, and documented response codes.
Expand an operation and choose **Try it out** to send a request to your local application.
POST and PATCH operations change the connected database, just like the frontend.
The generated description is available as [JSON](http://localhost:8080/v3/api-docs)
or [YAML](http://localhost:8080/v3/api-docs.yaml).

For editor-based requests, open [docs/reliefops.http](docs/reliefops.http) in IntelliJ IDEA
with HTTP Client support or VS Code with REST Client installed. Run requests individually
in numbered order, copying the created incident and request IDs into the variables at the top.
The examples cover creation, filtering, status progression, and expected validation/conflict errors.

| Method | Path | Success |
| --- | --- | --- |
| `POST` | `/api/incidents` | `201 Created`, response body and `Location` header |
| `GET` | `/api/incidents/{id}` | `200 OK` |
| `GET` | `/api/incidents?page=0&size=20` | `200 OK`, paginated results |
| `POST` | `/api/requests` | `201 Created`, response body and `Location` header |
| `GET` | `/api/requests/{id}` | `200 OK` |
| `GET` | `/api/requests?status=OPEN&incidentId={id}&page=0&size=20` | `200 OK`, paginated results |
| `PATCH` | `/api/requests/{id}/status` | `200 OK`, updated request |

IDs are UUIDs. Incident titles are required and at most 200 characters; incident locations are
required and at most 255 characters. Whitespace-only text is rejected and surrounding whitespace is stripped.
Urgency values are `LOW`, `MEDIUM`, `HIGH`, and `CRITICAL`.
Descriptions must be nonblank and at most 2,000 characters; locations must be nonblank
and at most 255 characters. Surrounding whitespace is stripped before persistence.

Request listing accepts optional `status`, `incidentId`, and `urgency` filters, which can be combined.
The optional `q` parameter searches descriptions and locations as a case-insensitive literal substring
(up to 200 characters). Surrounding whitespace is ignored; blank search text leaves results unfiltered.
Characters such as `%`, `_`, and `\` are searched literally. Search is applied before pagination.
Both listing endpoints accept a zero-based page (default 0) and a size of 1–100
(default 20). Results are ordered by creation time descending, with UUID descending as a tie-breaker.
The response contains `content`, `page`, `size`, `totalElements`, and `totalPages`.

Create an incident:

```bash
curl -i -X POST http://localhost:8080/api/incidents \
  -H 'Content-Type: application/json' \
  -d '{"title":"Flood response in District A","location":"Hatay"}'
```

To group a new request, add `"incidentId":"RETURNED_INCIDENT_UUID"` to its JSON body.
Omitting `incidentId` or using `null` creates an ungrouped request. Request responses include
`incidentId` (nullable). Unknown incident IDs return 404 when creating or filtering requests;
malformed UUIDs return 400. Filtering by an existing incident with no matching requests returns an empty page.

```bash
incident_id='REPLACE_WITH_RETURNED_INCIDENT_UUID'
curl "http://localhost:8080/api/incidents/$incident_id"
curl "http://localhost:8080/api/requests?incidentId=$incident_id&status=OPEN"
curl 'http://localhost:8080/api/requests?q=water&urgency=HIGH&status=OPEN'
```

Create a request:

```bash
curl -i -X POST http://localhost:8080/api/requests \
  -H 'Content-Type: application/json' \
  -d '{"description":"Drinking water needed for 20 people","location":"Hatay","urgency":"HIGH"}'
```

The response has this shape (IDs and timestamps vary):

```json
{
  "id": "9c4d2ef2-babb-463a-bd76-10acecd434d3",
  "description": "Drinking water needed for 20 people",
  "location": "Hatay",
  "urgency": "HIGH",
  "status": "OPEN",
  "createdAt": "2026-12-03T09:00:00Z",
  "updatedAt": "2026-12-03T09:00:00Z",
  "incidentId": null
}
```

Use the returned UUID in subsequent requests:

```bash
request_id='REPLACE_WITH_RETURNED_UUID'
curl "http://localhost:8080/api/requests/$request_id"
curl 'http://localhost:8080/api/requests?status=OPEN&page=0&size=10'
curl -X PATCH "http://localhost:8080/api/requests/$request_id/status" \
  -H 'Content-Type: application/json' \
  -d '{"status":"IN_PROGRESS"}'
curl -X PATCH "http://localhost:8080/api/requests/$request_id/status" \
  -H 'Content-Type: application/json' \
  -d '{"status":"FULFILLED"}'
```

### Status rules

```text
OPEN → IN_PROGRESS → FULFILLED
OPEN → CANCELLED
IN_PROGRESS → CANCELLED
```

Requests begin as `OPEN`. They can be cancelled while open or in progress.
Fulfilled and cancelled requests cannot be reopened. Repeating the current status is a successful
no-op and retains the existing update timestamp. Direct `OPEN → FULFILLED` is rejected.

JPA optimistic locking detects updates that overlap after reading the same version.
A conflicting update returns 409; retrieve the current state before deciding whether to retry.
There is no client-side version precondition (`If-Match`) or full audit history yet.

### Errors

Errors use Problem Details JSON (`application/problem+json`):

- `400`: invalid fields, malformed JSON, unsupported enums, invalid UUIDs, or invalid pagination.
- `404`: request or referenced incident does not exist.
- `409`: invalid status transition or overlapping update.

Example validation response:

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Request validation failed.",
  "instance": "/api/requests",
  "errors": {"description": "must not be blank"}
}
```

## Architecture and decisions

```mermaid
flowchart LR
    Browser[Browser] -->|HTTP| App[Spring Boot application]
    App -->|JPA / JDBC| Database[(PostgreSQL 17)]
    App -->|Serves| UI[HTML, CSS, JavaScript]
    UI -.->|Runs in| Browser
```

See the [architecture diagrams](docs/architecture.md) for the application components, create-request
sequence, request lifecycle, database schema, and startup / dependency injection flow.

The `incidents` and `requests` packages each group a business feature's HTTP, service, and persistence code.
`IncidentService` is the incident module's public service; its entity, repository, and controller are
package-private. Requests depend on this service to validate references and store an incident UUID,
without importing the incident entity or repository. PostgreSQL enforces the reference with a foreign key.
`common/ApiExceptionHandler` handles API errors. This is one Maven project and deployable application;
the business-module boundary uses Java packages and visibility, without a separate module framework.

- Controllers handle HTTP and validation; DTOs keep persistence entities out of the API contract.
- Services define transaction boundaries and map entities to responses within transactions.
- The entity owns status transitions; Hibernate dirty checking persists valid changes at commit.
- Flyway owns schema evolution. Database constraints protect required fields and allowed enums.
- UUIDs identify requests; timestamps use instants and PostgreSQL `TIMESTAMPTZ`.
- A version column prevents lost updates between overlapping transactions.
- Listing indexes match the supported sort and status filter.
- PostgreSQL 17 is used by both Compose and Testcontainers for environment consistency.
- V2 adds incidents and a nullable foreign key without changing V1 or losing existing requests.
- There is no cross-module JPA entity association; each module owns its persistence model.
- Incident listing and incident-scoped request listing have indexes matching their sort order.
- Request filters use Spring Data JPA specifications to combine predicates in one paginated query.
  Substring search is suitable for the portfolio dataset; the listing B-tree indexes do not provide
  a dedicated full-text or substring-search index.

No inventory, assignments, notifications, security, or deployment environment is implemented.
The API currently allows any caller to create and change requests, so it is intended for local demonstration.

## Verify and package

With Docker running:

```bash
./mvnw --batch-mode --no-transfer-progress verify
java -jar target/reliefops-0.1.0.jar
```

The JAR needs a running database, such as the Compose service. Tests use isolated temporary
PostgreSQL containers and do not use or clear the Compose database.

Tests cover:

- Domain status transitions, terminal states, normalization, and repeated-status behavior.
- MVC validation, error contracts, resource locations, and conflict responses using Mockito.
- Real HTTP requests through a running server to PostgreSQL: persistence, pagination/filtering,
  lifecycle rules, rollback after rejected changes, missing records, and invalid input.
- Database constraints and optimistic locking between two persistence contexts.
- Application-context startup against PostgreSQL.
- Serving the browser interface and its static assets from the application.
- Generated OpenAPI coverage, response schemas, and Swagger UI availability for both modules.
- Incident creation, retrieval, validation, pagination, and combined request filters.
- Invalid incident references, foreign-key protection, and upgrading a V1 database with existing requests.
- Search across pages, combined urgency filters, literal search punctuation, and query-length validation.

The current suite runs **65 tests**. Browser checks also exercise incident selection, request creation,
status changes, search and filter recovery, mobile dialogs, and network-error recovery; these browser
checks are separate from the Maven/GitHub Actions test suite.

For domain and MVC tests without Docker:

```bash
./mvnw -Dtest=ReliefRequestTest,ReliefRequestControllerTest test
```

GitHub Actions runs `verify` on pushes and pull requests using Java 21 and the runner's Docker daemon.
Successful runs upload the executable JAR; test reports are uploaded even on failure.
This pipeline verifies and packages the project; it does not deploy it.

## Follow-up work

Add authentication and role/ownership checks for this workflow.
Consider additional business modules after defining their responsibilities. Production deployment,
observability, an audit trail, and client version preconditions remain future work.
