# ReliefOps architecture diagrams

These diagrams describe the current implementation. The modular monolith has `incidents` and
`requests` business packages, one Spring Boot deployment, and one PostgreSQL database. The browser
interface is packaged in the same JAR as the API. Authentication and production deployment are future work.

| Diagram | Question it answers |
| --- | --- |
| [Application overview](#application-overview) | What runs where, and how do the parts connect? |
| [Create-request sequence](#create-request-sequence) | What happens when someone submits the form? |
| [Request lifecycle](#request-lifecycle) | Which status changes are allowed? |
| [Database schema](#database-schema) | What is stored, and what protects the data? |
| [Startup and dependency injection](#startup-and-dependency-injection) | How does Spring discover and connect the application classes? |

## Application overview

```mermaid
flowchart LR
    Browser[Browser]
    Database[(PostgreSQL 17)]

    subgraph App[One Spring Boot application]
        Static[Static HTML, CSS, JavaScript]
        subgraph Requests[requests module]
            Controller[ReliefRequestController]
            Service[ReliefRequestService]
            Repository[ReliefRequestRepository]
            Controller --> Service
            Service --> Repository
        end
        subgraph Incidents[incidents module]
            IncidentController[IncidentController]
            IncidentAPI[IncidentService - public API]
            IncidentRepository[IncidentRepository - internal]
            IncidentController --> IncidentAPI
            IncidentAPI --> IncidentRepository
        end
        ORM[Hibernate / JDBC]
        Flyway[Flyway]

        Repository --> ORM
        IncidentRepository --> ORM
        Service -->|Validate incident ID| IncidentAPI
    end

    Browser -->|GET / and assets| Static
    Browser -->|fetch /api/requests| Controller
    Browser -->|fetch /api/incidents| IncidentController
    ORM -->|SQL| Database
    Flyway -->|Startup migrations| Database

    click Static "https://github.com/ececanga/reliefops-portfolio/tree/main/src/main/resources/static" "Frontend source"
    click Controller "https://github.com/ececanga/reliefops-portfolio/blob/main/src/main/java/com/example/reliefops/requests/ReliefRequestController.java" "Request HTTP endpoints"
    click Service "https://github.com/ececanga/reliefops-portfolio/blob/main/src/main/java/com/example/reliefops/requests/ReliefRequestService.java" "Request transactions and orchestration"
    click Repository "https://github.com/ececanga/reliefops-portfolio/blob/main/src/main/java/com/example/reliefops/requests/ReliefRequestRepository.java" "Request queries"
    click IncidentController "https://github.com/ececanga/reliefops-portfolio/blob/main/src/main/java/com/example/reliefops/incidents/IncidentController.java" "Incident HTTP endpoints"
    click IncidentAPI "https://github.com/ececanga/reliefops-portfolio/blob/main/src/main/java/com/example/reliefops/incidents/IncidentService.java" "Public incident service"
    click IncidentRepository "https://github.com/ececanga/reliefops-portfolio/blob/main/src/main/java/com/example/reliefops/incidents/IncidentRepository.java" "Incident persistence"
    click Flyway "https://github.com/ececanga/reliefops-portfolio/tree/main/src/main/resources/db/migration" "Database migrations"
```

The frontend, controller, service, repository, and Flyway nodes link to their source on GitHub's
`main` branch. These links become useful after the implementation is pushed. Some Markdown
previewers disable diagram links; the regular source links below work independently.

Spring Boot serves the [frontend assets](../src/main/resources/static/) and API on the same origin.
There is no separate frontend server. PostgreSQL runs in its own container for local development;
Compose starts the database, while Java runs the application on the host.

The [controller](../src/main/java/com/example/reliefops/requests/ReliefRequestController.java)
handles HTTP; the [service](../src/main/java/com/example/reliefops/requests/ReliefRequestService.java)
defines transactions; the [repository](../src/main/java/com/example/reliefops/requests/ReliefRequestRepository.java)
provides persistence operations. The entity owns the status rules. Exceptions propagate through
Spring MVC to [ApiExceptionHandler](../src/main/java/com/example/reliefops/common/ApiExceptionHandler.java)
for the implemented validation, not-found, and conflict responses.

The requests module uses only [IncidentService](../src/main/java/com/example/reliefops/incidents/IncidentService.java)
to validate incident references. The incident entity and repository are package-private, so requests
cannot import them. Requests store an optional UUID; PostgreSQL enforces it as a foreign key.
The incidents module has no dependency on requests. This is a Java package boundary within one Maven
project, without Spring Modulith or a multi-project build.

Request listing combines incident, status, urgency, and literal description/location search using
Spring Data JPA specifications. Filtering happens in PostgreSQL before sorting and pagination.
The browser's summary counts remain scoped to the selected incident, independently of board search
and urgency filters. Incident cards offer quick selection; the dropdown retains every incident.

## Create-request sequence

```mermaid
sequenceDiagram
    actor User
    participant UI as Browser / app.js
    participant API as MVC / ReliefRequestController
    participant Service as Service and transaction boundary
    participant Incidents as IncidentService
    participant Repo as ReliefRequestRepository
    participant ORM as Hibernate / JDBC
    participant DB as PostgreSQL

    User->>UI: Fill in the form and submit
    UI->>API: POST /api/requests with JSON
    API->>API: Deserialize and validate CreateReliefRequest
    alt Invalid input
        API-->>UI: 400 Problem Details with validation errors
        UI-->>User: Show errors and keep the form inputs
    else Valid input
        API->>Service: create(input)
        Note over Service: Spring begins a write transaction
        opt Incident ID supplied
            Service->>Incidents: requireExists(incidentId)
            Incidents->>DB: Existence check through its own repository
            DB-->>Incidents: Incident exists
            Incidents-->>Service: Reference accepted
        end
        Service->>Service: Construct ReliefRequest with OPEN status
        Service->>Repo: save(entity)
        Repo->>ORM: Persist the entity
        Note over ORM: Generate UUID and schedule the insert
        ORM-->>Repo: Managed entity
        Repo-->>Service: Saved entity
        Service->>Service: Map entity to ReliefRequestResponse
        Note over Service,DB: Transaction completion flushes pending SQL and commits
        ORM->>DB: INSERT relief_requests and COMMIT
        DB-->>ORM: Success
        Service-->>API: Response DTO after successful commit
        API-->>UI: 201 Created, JSON body, Location header
        UI->>API: Refresh list and totals
        UI-->>User: Show the new request and confirmation
    end
```

This is the successful persistence path, plus the invalid-input branch. The service participant
includes Spring's transaction interception: the response DTO is constructed inside the service
method, but the caller receives it only after the transaction completes successfully.
Hibernate translates persistence operations into SQL; Flyway runs migrations at startup, not
for each API call.
The optional-incident branch shows a valid reference. A missing incident raises
`IncidentNotFoundException`, rolls back the transaction, and returns 404 before a request is saved.

Trace the code through [createRequest()](../src/main/resources/static/app.js),
[ReliefRequestController.create()](../src/main/java/com/example/reliefops/requests/ReliefRequestController.java),
and [ReliefRequestService.create()](../src/main/java/com/example/reliefops/requests/ReliefRequestService.java).

## Request lifecycle

```mermaid
stateDiagram-v2
    [*] --> OPEN: Create request
    OPEN --> IN_PROGRESS: Start request
    OPEN --> CANCELLED: Cancel request
    IN_PROGRESS --> FULFILLED: Mark fulfilled
    IN_PROGRESS --> CANCELLED: Cancel request
    FULFILLED --> [*]
    CANCELLED --> [*]
```

Fulfilled and cancelled requests are terminal. Direct `OPEN → FULFILLED` and reopening a terminal
request return 409. Repeating the current status is an allowed no-op for every state; it does not
change `updatedAt`. Those no-ops are omitted from the arrows for readability.

[RequestStatus.canTransitionTo()](../src/main/java/com/example/reliefops/requests/RequestStatus.java)
defines the allowed transitions. [ReliefRequest.transitionTo()](../src/main/java/com/example/reliefops/requests/ReliefRequest.java)
enforces them and updates the timestamp. The frontend offers the corresponding actions, while
the backend remains responsible for enforcing the rules.

## Database schema

```mermaid
erDiagram
    incidents |o..o{ relief_requests : groups
    incidents {
        uuid id PK "NOT NULL; generated by Hibernate"
        varchar title "NOT NULL; max 200; nonblank"
        varchar location "NOT NULL; max 255; nonblank"
        timestamptz created_at "NOT NULL"
    }
    relief_requests {
        uuid id PK "NOT NULL; generated by Hibernate"
        uuid incident_id FK "nullable; existing requests remain ungrouped"
        varchar description "NOT NULL; max 2000; nonblank"
        varchar location "NOT NULL; max 255; nonblank"
        varchar urgency "NOT NULL; LOW, MEDIUM, HIGH, CRITICAL"
        varchar status "NOT NULL; OPEN, IN_PROGRESS, FULFILLED, CANCELLED"
        timestamptz created_at "NOT NULL"
        timestamptz updated_at "NOT NULL"
        bigint version "NOT NULL; optimistic locking"
    }
```

An incident has zero or many requests. Each request belongs to zero or one incident.
Deleting a referenced incident is restricted by the database. The relationship is non-identifying:
requests retain their own UUID primary key. Flyway's `flyway_schema_history` metadata table is omitted.

The [V1 migration](../src/main/resources/db/migration/V1__create_relief_requests.sql) defines the schema:

- Required columns, length limits, and `CHECK` constraints for allowed enum values.
- Text checks reject empty or space-only descriptions and locations; API `@NotBlank` validation
  also rejects other whitespace-only input.
- Indexes on `(created_at DESC, id DESC)` and `(status, created_at DESC, id DESC)` support listing.
- `version` is mapped with JPA `@Version`. Hibernate checks and increments it when updating an entity,
  detecting overlapping writes based on the same version.

The [V2 migration](../src/main/resources/db/migration/V2__add_incidents.sql) adds `incidents`, its listing
index, the nullable request reference and foreign key, and an index on
`(incident_id, created_at DESC, id DESC)`. Existing requests remain intact with a null incident ID.

The enum checks enforce allowed stored values. The allowed transitions between those values are
enforced by the Java domain model. [Hibernate configuration](../src/main/resources/application.yaml)
uses `ddl-auto: validate`, so Hibernate checks the migrated schema instead of creating it.

## Startup and dependency injection

```mermaid
flowchart TD
    Main[ReliefopsApplication.main] --> Run[SpringApplication.run]
    Run --> Settings[Read application configuration]
    Settings --> Setup[Automatic configuration and component discovery]

    Setup --> Scan[Component scan under com.example.reliefops]
    Scan --> Components[Discover both modules and exception advice]

    Setup --> Persistence[JPA automatic configuration]
    Persistence --> DataSource[Configure PostgreSQL connectivity]
    DataSource --> Migrate[Flyway applies migrations]
    Migrate --> Hibernate[Hibernate validates entity mappings and initializes JPA]
    Hibernate --> Proxy[Create repository proxies]

    Components --> Resolve[Resolve constructor dependencies]
    Proxy --> Resolve
    Resolve --> IncidentService[Supply incident repository to IncidentService]
    Resolve --> Service[Supply request repository to ReliefRequestService]
    IncidentService -->|Constructor injection| Service
    Service --> Controller[Supply services to their controllers]
    IncidentService --> Controller

    Setup --> Web[Configure embedded Tomcat, MVC, and static resources]
    Controller --> Ready[Application ready to handle requests]
    Web --> Ready
```

This shows the important dependencies rather than every framework initialization callback.
The database must be reachable for normal startup. Running the application does not automatically
start Compose. Tests import [TestcontainersConfiguration](../src/test/java/com/example/reliefops/TestcontainersConfiguration.java),
which supplies a temporary database and its connection details instead.

[ReliefopsApplication](../src/main/java/com/example/reliefops/ReliefopsApplication.java) sits above
the `incidents`, `requests`, and `common` packages. Its `@SpringBootApplication` enables component scanning there.
Spring discovers `@RestController`, `@Service`, and `@RestControllerAdvice` components. Spring Data's
repository infrastructure creates the repository implementation as a proxy.

Component scanning discovers application components. Constructor injection supplies their dependencies:

```text
IncidentRepository proxy → IncidentService(repository) → IncidentController(service)
RequestRepository proxy + IncidentService → ReliefRequestService(repository, incidents) → ReliefRequestController(service)
```

Moving an annotated component outside the default package tree requires additional discovery
configuration; constructor injection alone does not make it discoverable.

## Keeping the diagrams accurate

Update the relevant diagram when changing the API flow, status rules, schema, component boundaries,
or startup configuration. Keep future designs explicitly labelled as proposals.
Mermaid diagrams render in GitHub Markdown; see [GitHub's diagram documentation](https://docs.github.com/en/get-started/writing-on-github/working-with-advanced-formatting/creating-diagrams).
