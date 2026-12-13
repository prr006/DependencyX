# DependencyX

**DependencyX** analyses Maven `pom.xml` files: it parses them with Apache Maven's
own model, extracts declared dependencies and build plugins, persists the results in a
relational database (PostgreSQL in production, H2 as a zero-config fallback), and checks
each artifact against the latest versions published to Maven Central.

> This repository is a monorepo:
>
> | Path        | Stack                                        |
> |-------------|----------------------------------------------|
> | `backend/`  | Spring Boot 3 (Java 17 source level) + Maven |
> | `frontend/` | React 18 + TypeScript + Vite + Vitest        |
> | `docker/`   | Docker Compose service for PostgreSQL        |
> | `examples/` | A sample `pom.xml` for a first run           |

---

## Features

- **Real pom.xml parsing** using `org.apache.maven:maven-model` (`MavenXpp3Reader`),
  with `${property}` placeholder resolution and inherited parent coordinates.
- **Dependency extraction** — declared dependencies, scopes, optional flags, build
  plugins, and dependencies from profiles marked `activeByDefault`.
- **Freshness checks** against Maven Central `maven-metadata.xml` (configurable
  repository URL). The `release` value is preferred over `latest` so a snapshot does
  not become the advertised stable version. Network lookups have connect/read timeouts
  and degrade gracefully to `UNKNOWN`.
- **Maven-aware version comparison** using Maven's own `ComparableVersion`.
- **Persistence** of projects and their dependencies (PostgreSQL / H2), with cascading
  deletes and summaries fetched without N+1 count queries.
- **Dashboard** with real project, total artifact, outdated, up-to-date and unknown
  counts plus recently analysed projects.
- **Analysis workflow** with inline XML, file upload, example loading, client and server
  validation, progress states, and useful safe errors.
- **Dependency results** with search, status/type filters, sorting, optional flags,
  scopes, declared versions and latest versions.
- **Interactive direct-dependency graph** — project root, direct dependencies and build
  plugins with status colours, node selection details, zooming, panning and fit-to-view.
  Build plugins use a separate lane and dashed styling. Only direct declarations are
  shown; no transitive edges are invented.
- **Project management** with search, sorting, refresh and delete actions.
- **REST API** documented with OpenAPI (Swagger UI at `/swagger-ui.html`).
- **Automated tests** — JUnit 5 for the backend, Vitest + React Testing Library for the
  front-end.

### Dependency status values

| Status       | Meaning                                                                 |
|--------------|-------------------------------------------------------------------------|
| `UP_TO_DATE` | Declared version equals the latest known release.                        |
| `OUTDATED`   | A newer release exists upstream.                                        |
| `SNAPSHOT`   | The declared version is a development snapshot.                         |
| `MANAGED`    | No concrete version is declared (parent/BOM/placeholder).               |
| `UNKNOWN`    | Repository metadata could not be reached, or no public metadata exists. |

---

## Prerequisites

| Tool       | Version | Used for                                      |
|------------|---------|-----------------------------------------------|
| JDK        | 17+     | Backend (source/target compatibility is 17)   |
| Maven      | 3.9+    | Backend build/test                            |
| Node.js    | 22.12+  | Frontend (Vite 8 / Vitest 5)                  |
| PostgreSQL | 14+     | Default database (H2 via `SPRING_PROFILES_ACTIVE=h2`) |
| Docker     | 24+     | Optional PostgreSQL container                 |

The backend is validated on Java 25 with Mockito 5.25.0 and Byte Buddy 1.18.17. Those
versions are pinned in `backend/pom.xml` because the older versions selected by Spring
Boot 3.2.5 do not support Java 25 class files. Java source/target remains 17.

---

## Quick start

### 1. Start PostgreSQL, then the backend

```bash
docker compose -f docker/docker-compose.yml up -d   # PostgreSQL on localhost:5432
cd backend
mvn clean test             # run the backend test suite
mvn spring-boot:run        # API on http://localhost:8080 (postgres profile)
```

The default profile is `postgres` and connects to
`jdbc:postgresql://localhost:5432/dependencyx` (user/password `dependencyx`) — the
compose command above provides exactly that database, so no environment variable is
needed. The API is available at `http://localhost:8080/api/...`; Swagger UI is at
`http://localhost:8080/swagger-ui.html`.

Prefer no external database? The embedded H2 profile remains a one-liner:

```bash
SPRING_PROFILES_ACTIVE=h2 mvn spring-boot:run
```

### 2. Start the frontend

In a second terminal:

```bash
cd frontend
npm ci
npm run dev                # http://localhost:5173
```

Vite proxies `/api` requests to `http://localhost:8080`. Open
`http://localhost:5173`, choose **Analyze**, then paste a pom, upload the sample at
`examples/sample-pom.xml`, or click **Load example**.

### 3. PostgreSQL configuration details

The `postgres` profile (the default) is defined in `application-postgres.yml` and
targets `jdbc:postgresql://localhost:5432/dependencyx` with user/password `dependencyx`.
Override the connection explicitly when needed:

```bash
DB_URL=jdbc:postgresql://localhost:5432/dependencyx \
DB_USERNAME=dependencyx \
DB_PASSWORD=dependencyx \
mvn spring-boot:run
```

The PostgreSQL profile uses `ddl-auto: update`. For a managed production deployment,
replace this with your migration tool of choice.

**Existing databases.** The startup upgrade is additive: if the database predates the
optional-flag enhancement, Hibernate adds `optional_dep` as a *nullable* boolean (a
`NOT NULL` column without a default cannot be added to a non-empty table and would abort
the update), and pre-existing rows read back as `false`. To tighten the column
afterwards — optional, run once as a superuser:

```sql
UPDATE dependencies SET optional_dep = false WHERE optional_dep IS NULL;
ALTER TABLE dependencies ALTER COLUMN optional_dep SET NOT NULL;
```

---

## Production build

Backend:

```bash
cd backend
mvn clean package
java -jar target/dependencyx-backend.jar
```

Frontend:

```bash
cd frontend
npm ci
npm run typecheck
npm test
npm run build
```

The production frontend assets are written to `frontend/dist/`. Serve them with any
static web server and point its `/api` route at the Spring Boot service, or behind the
same reverse proxy as the backend.

---

## Configuration

The backend reads `backend/src/main/resources/application.yml`; every value can be
overridden with an environment variable.

| Variable                          | Default                               | Description                                      |
|-----------------------------------|---------------------------------------|--------------------------------------------------|
| `SPRING_PROFILES_ACTIVE`          | `postgres`                            | `postgres` (default) or `h2`                   |
| `SERVER_PORT`                     | `8080`                                | HTTP port                                        |
| `DB_URL`                          | `jdbc:postgresql://localhost:5432/dependencyx` | JDBC URL (postgres profile)              |
| `DB_USERNAME` / `DB_PASSWORD`     | `dependencyx`                         | Postgres credentials                             |
| `DEPENDENCYX_REPOSITORY_URL`      | `https://repo1.maven.org/maven2`      | Maven repository for version metadata            |
| `DEPENDENCYX_REPOSITORY_ENABLED`  | `true`                                | Set `false` for fully offline analysis           |
| `DEPENDENCYX_CORS_ORIGINS`        | `http://localhost:5173,http://127.0.0.1:5173,...` | Comma-separated allowed CORS origins for `/api/**` |

Request limits:

- Maximum uploaded pom file: **5,000,000 bytes** (`spring.servlet.multipart.max-file-size`).
- Maximum inline `pomContent`: **5,000,000 characters**, matching the database column.
- Maximum project name: **200 characters**; the pom's name/artifactId is used when no
  explicit name is supplied.

No credentials are required for H2 or for public Maven Central metadata. Do not commit
`.env` files or database passwords; `.gitignore` excludes local environment files.

---

## REST API

| Method | Path                         | Description                                          |
|--------|------------------------------|------------------------------------------------------|
| POST   | `/api/analyze`               | Analyse inline pom XML without persisting            |
| POST   | `/api/analyze/upload`        | Analyse an uploaded `pom.xml` without persisting     |
| POST   | `/api/projects`              | Analyse inline pom XML and persist it                |
| POST   | `/api/projects/upload`       | Upload, analyse and persist a `pom.xml`              |
| GET    | `/api/projects`              | List projects (newest first) with summary counts     |
| GET    | `/api/projects/{id}`         | Full project analysis and dependency breakdown       |
| POST   | `/api/projects/{id}/refresh` | Re-run freshness checks for a stored project         |
| DELETE | `/api/projects/{id}`         | Delete a project and its dependencies                |
| GET    | `/actuator/health`           | Health endpoint                                     |

Example:

```bash
curl -X POST http://localhost:8080/api/analyze \
  -H 'Content-Type: application/json' \
  -d '{"name":"demo","pomContent":"<project>...</project>"}'
```

All errors use a consistent envelope:

```json
{
  "status": 400,
  "error": "POM_PARSE_ERROR",
  "message": "pom.xml is missing <artifactId>",
  "timestamp": "2026-01-01T00:00:00Z"
}
```

Unexpected failures are logged server-side and return a generic message; stack traces
and internal exception details are not exposed to the frontend.

---

## Testing

### Backend

```bash
cd backend
mvn clean test
mvn clean package
```

Coverage includes:

- Maven's `ComparableVersion` wrapper and Maven-style release/snapshot ordering.
- `PomAnalyzer` coordinate validation, property resolution, optional flags, scopes,
  active-by-default profiles, plugins and malformed/missing coordinates.
- `VersionChecker` metadata parsing, release preference and offline/HTTP-error behavior.
- `AnalysisService` name validation, stats and optional propagation.
- JPA repository persistence, cascading deletes, entity-graph loading and summary counts.
- Refresh timestamp ordering: `updatedAt` is guaranteed to advance even when the wall
  clock ties or steps back (no sleeps in tests).
- Legacy-database upgrades: `optional_dep` is added as nullable to a non-empty schema
  without failing, and legacy rows read as `false`.
- Full REST lifecycle against H2 (create → list → get → refresh → delete), JSON and
  multipart validation, safe error envelopes and 404 behavior.

### Frontend

```bash
cd frontend
npm ci
npm run typecheck
npm test
npm run build
```

Coverage includes API client and multipart uploads, route navigation, example loading,
stale-file clearing, file-upload analysis, backend error display, dashboard roll-ups,
dependency search/filter, project search/refresh/delete, project detail refresh, graph
node selection (including the stale-selection reset when the dependency set changes),
status styling, plugin distinction, zoom/fit controls and graph empty states.

---

## Continuous integration

`.github/workflows/ci.yml` runs on pushes to `main` and on every pull request:

- **Backend** — `mvn -B test`, then `mvn -B -DskipTests package`, on Temurin JDK 17
  with the Maven dependency cache enabled.
- **Frontend** — `npm ci`, `npm run typecheck`, `npm test` and `npm run build` on
  Node 22 with the npm cache keyed on `frontend/package-lock.json`.

---

## Project layout

```text
backend/
  src/main/java/com/dependencyx/backend/
    controller/   REST endpoints
    service/      PomAnalyzer, VersionChecker, AnalysisService, ProjectService
    repository/   Spring Data JPA repositories
    model/        JPA entities and enums
    dto/          API request/response records
    exception/    domain exceptions and global error handling
    config/        CORS, OpenAPI, timed RestTemplate
    util/         Maven-backed VersionComparator
  src/test/       JUnit 5 tests
frontend/
  src/
    api/          axios client and safe error helper
    pages/        Dashboard, Analyze, Projects, ProjectDetail, About
    components/   Layout, DependencyTable, StatsCards, StatusBadge, ...
    tests/        Vitest + React Testing Library tests
    types.ts      shared TypeScript types
docker/
  docker-compose.yml   PostgreSQL service
  init.sql             container initialisation
examples/
  sample-pom.xml       a pom you can analyse immediately
```

---

## Design notes and limitations

- **Only direct declarations are analysed.** The interactive graph is a direct-dependency
  graph. Transitive dependency resolution is not implemented, and a direct dependency's
  own dependencies are not fetched or drawn.
- **Parent and BOM inheritance is not resolved across the network.** A dependency with
  no version, or with an unresolved `${...}` version, is reported as `MANAGED`.
- **No CVE/vulnerability scanning.** DependencyX reports freshness only. `UP_TO_DATE`
  does not mean a library is free of vulnerabilities.
- **Public metadata by default.** Private repositories and authentication are not
  configured. Point `DEPENDENCYX_REPOSITORY_URL` at a mirror if needed.
- **Version metadata is best-effort.** If the repository is unavailable, analysis still
  completes and affected dependencies are `UNKNOWN`.
- **Single-user local application.** There is no authentication, authorisation or
  multi-tenant separation.
- **H2 is intended for local development and tests.** Use PostgreSQL for durable data.
