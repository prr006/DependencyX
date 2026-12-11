# DependencyX

**DependencyX** analyses Maven `pom.xml` files: it parses them with Apache Maven's
own model, extracts declared dependencies and build plugins, persists the results in a
relational database (PostgreSQL in production, H2 as a zero-config fallback), and checks
each artifact against the latest versions published to Maven Central.

> This repository is a monorepo:
>
> | Path        | Stack                                   |
> |-------------|-----------------------------------------|
> | `backend/`  | Spring Boot 3 (Java 17) + Maven + JPA   |
> | `frontend/` | React 18 + TypeScript + Vite + Vitest   |
> | `docker/`   | `docker-compose.yml` for PostgreSQL     |

---

## Features

- **Real pom.xml parsing** using `org.apache.maven:maven-model` (`MavenXpp3Reader`),
  with `${property}` placeholder resolution.
- **Dependency extraction** — normal dependencies, test/provided scopes, build plugins,
  and `activeByDefault` profile dependencies.
- **Freshness checks** against Maven Central `maven-metadata.xml` (configurable
  repository URL), with graceful degradation when the repository is unreachable.
- **Persistence** of projects and their dependency graphs (PostgreSQL / H2).
- **Dashboard, analysis, project list and detail** views in the React front-end.
- **REST API** documented with OpenAPI (Swagger UI at `/swagger-ui.html`).
- **Automated tests** — JUnit 5 for the backend, Vitest + React Testing Library for the
  front-end.

### Dependency status values

| Status     | Meaning                                                              |
|------------|----------------------------------------------------------------------|
| `UP_TO_DATE` | Declared version equals the latest known release.                   |
| `OUTDATED`   | A newer version exists upstream.                                    |
| `SNAPSHOT`   | The declared version is a development snapshot.                     |
| `MANAGED`    | Version is imported from a parent/BOM and not explicitly declared. |
| `UNKNOWN`    | Repository metadata could not be reached (offline / private).      |

---

## Prerequisites

| Tool            | Version | Used for            |
|-----------------|---------|---------------------|
| JDK             | 17+     | Backend             |
| Maven           | 3.8+    | Backend build/test  |
| Node.js         | 18+     | Frontend            |
| PostgreSQL      | 14+     | Production DB (optional — H2 is the default) |

---

## Quick start

### 1. Database (optional)

The backend **defaults to an in-memory H2 database**, so you can run it with no external
database at all. To use PostgreSQL instead:

```bash
docker compose -f docker/docker-compose.yml up -d
```

This starts PostgreSQL on `localhost:5432` with database/user/password `dependencyx`.
Then run the backend with the `postgres` profile (see Configuration below).

### 2. Backend

```bash
cd backend
mvn clean install          # builds and runs the JUnit tests
mvn spring-boot:run        # starts the API on http://localhost:8080
```

The API will be available at `http://localhost:8080/api/...` and Swagger UI at
`http://localhost:8080/swagger-ui.html`.

### 3. Frontend

```bash
cd frontend
npm install
npm run dev                # dev server on http://localhost:5173 (proxies /api -> :8080)
npm run build              # type-check + production build into frontend/dist
npm test                   # Vitest unit/component tests
```

Open `http://localhost:5173`, click **Analyze**, load the example pom (or paste your own),
and inspect the results.

---

## Configuration

The backend is configured through `backend/src/main/resources/application.yml` and can be
overridden with environment variables:

| Variable                          | Default                              | Description                                   |
|-----------------------------------|--------------------------------------|-----------------------------------------------|
| `SPRING_PROFILES_ACTIVE`          | `h2`                                 | `h2` or `postgres`                            |
| `SERVER_PORT`                     | `8080`                               | HTTP port                                     |
| `DB_URL`                          | `jdbc:postgresql://localhost:5432/...`| JDBC URL (postgres profile)                   |
| `DB_USERNAME` / `DB_PASSWORD`     | `dependencyx`                        | Postgres credentials                          |
| `DEPENDENCYX_REPOSITORY_URL`      | `https://repo1.maven.org/maven2`     | Maven repository for version metadata         |
| `DEPENDENCYX_REPOSITORY_ENABLED`  | `true`                               | Set `false` for fully offline analysis        |
| `DEPENDENCYX_CORS_ORIGINS`        | `http://localhost:5173,...`          | Allowed CORS origins for `/api/**`            |

Example — run against PostgreSQL:

```bash
SPRING_PROFILES_ACTIVE=postgres \
DB_PASSWORD=dependencyx \
mvn spring-boot:run
```

---

## REST API

| Method | Path                       | Description                                          |
|--------|----------------------------|------------------------------------------------------|
| POST   | `/api/analyze`             | Analyse a pom.xml (inline JSON), do **not** persist  |
| POST   | `/api/analyze/upload`      | Analyse an uploaded `pom.xml` file, do not persist  |
| POST   | `/api/projects`            | Analyse a pom.xml and persist it as a project        |
| POST   | `/api/projects/upload`     | Upload + persist a pom.xml as a project              |
| GET    | `/api/projects`            | List projects (newest first)                         |
| GET    | `/api/projects/{id}`       | Full analysis for a project                          |
| POST   | `/api/projects/{id}/refresh` | Re-run version freshness checks                   |
| DELETE | `/api/projects/{id}`       | Delete a project and its dependencies                |

Example:

```bash
curl -X POST http://localhost:8080/api/analyze \
  -H 'Content-Type: application/json' \
  -d '{"name":"demo","pomContent":"<paste pom.xml here>"}'
```

---

## Testing

### Backend (JUnit 5)

```bash
cd backend
mvn test
```

Covers:
- `VersionComparator` (semantic version ordering, qualifiers, snapshots, trailing zeros)
- `PomAnalyzer` (real pom parsing, property resolution, plugin extraction)
- `VersionChecker` (Maven Central metadata parsing + status evaluation)
- `AnalysisControllerIntegrationTest` — full REST lifecycle (create → list → get →
  refresh → delete) against H2, with only the network layer mocked.

### Frontend (Vitest)

```bash
cd frontend
npm test
```

Covers API client, routing, the analyze workflow, and the status/table components.

---

## Project layout

```
backend/
  src/main/java/com/dependencyx/backend/
    controller/   REST endpoints
    service/      PomAnalyzer, VersionChecker, AnalysisService, ProjectService
    repository/   Spring Data JPA repositories
    model/        JPA entities + enums
    dto/          API response records
    config/       CORS, OpenAPI, RestTemplate
    util/         VersionComparator
  src/test/       JUnit 5 tests
frontend/
  src/
    api/          axios client
    pages/        Dashboard, Analyze, Projects, ProjectDetail, About
    components/   Layout, DependencyTable, StatsCards, StatusBadge, ...
    tests/        Vitest tests
    types.ts      shared TypeScript types
docker/
  docker-compose.yml   PostgreSQL service
examples/
  sample-pom.xml       a pom you can analyse immediately
```

---

## Known limitations

- **Vulnerability / CVE scanning** is out of scope. DependencyX reports freshness
  (outdated versions) only; it does not assert that a version is free of known
  vulnerabilities.
- **BOM / parent version inheritance** is not resolved across the network. Dependencies
  whose version is managed by a parent or `<dependencyManagement>` import are reported as
  `MANAGED`.
- **Live Maven Central lookups** require network access. When the repository is
  unreachable, dependency status falls back to `UNKNOWN` instead of failing.
