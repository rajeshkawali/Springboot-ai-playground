# Module 20 — Production

Status: **implemented; structurally verified end-to-end except the actual `docker build`
(Docker daemon wasn't running in this environment - see §6).**

## 1. Explanation

The final module closes the loop from "runs on my machine" to "runs as a container, with the
operational surface a real deployment needs" - all six of the spec's concepts, each mapped to
something concrete:

| Spec concept | Implementation |
|---|---|
| Docker Compose | `docker-compose.yml` gains an `app` service (built from the new `Dockerfile`), wired to `postgres`/`redis`/`ollama` by name with `depends_on: condition: service_healthy` |
| Environment Variables | `.env.example` documents every variable the app reads, none with a hardcoded secret default (consistent with Module 18) |
| Health Checks | Already existed since Module 1 (`/actuator/health`); this module adds a real container-level check (`Dockerfile HEALTHCHECK`, compose `healthcheck:`) that actually calls it |
| Readiness | `management.endpoint.health.probes.enabled: true` exposes `/actuator/health/readiness` and `/actuator/health/liveness` - the Docker/compose healthchecks probe *readiness* specifically, not just liveness |
| Logging | A new `prod` profile switches console logging to structured ECS-shaped JSON (`logging.structured.format.console: ecs`) - what a real log aggregator expects, instead of the dev-friendly plain-text format |
| Profiles | The new `prod` profile (composable with the existing `ollama` profile, e.g. `prod,ollama`) tightens logging, disables Swagger, and hides health details - `spring.profiles.active` was already a documented mechanism (`ollama`); this is the first profile that changes *behavior* for a deployment tier rather than swapping a model provider |

### Design decisions

- **`probes.enabled: true` unconditionally**, not just under Spring Boot's Kubernetes
  auto-detection. The Dockerfile's own `HEALTHCHECK` and docker-compose's `app.healthcheck`
  both need `/actuator/health/readiness` to exist in a plain Docker Compose deployment, which
  isn't Kubernetes and wouldn't otherwise trigger Boot's auto-detected probe groups.
- **The `prod` profile *layers onto* the defaults, it doesn't replace them.** Multi-document
  YAML profile blocks in Spring only override what they explicitly set - so `prod` still
  inherits the base `spring.ai.model.chat: anthropic`, the Redis/DB health exclusions, etc.
  Real deployments would combine `prod` with `ollama` (`--spring.profiles.active=prod,ollama`)
  if running a local model in production too.
- **A real bug found while verifying this module**: with the `prod` profile disabling
  Swagger, hitting `/swagger-ui.html` returned a `500` instead of the correct `404`. Root cause:
  the exact same class of bug fixed in Module 18
  (`GlobalExceptionHandler`'s `@ExceptionHandler(Exception.class)` catch-all intercepting a more
  specific exception type before Spring's own handling could run) - this time for
  `NoResourceFoundException`, Spring MVC's real 404 for an unmatched static-resource request.
  Fixed the same way: an explicit `@ExceptionHandler(NoResourceFoundException.class)` mapping to
  `404`. This is the second time this exact bug class has been found by testing a
  not-obviously-related feature (guardrail auth failures in Module 18, disabled-endpoint 404s
  here) - both times because a broad catch-all silently absorbed a more specific, already-correct
  Spring exception type.
- **The Dockerfile installs `curl`** in the runtime stage purely for its own `HEALTHCHECK`.
  `eclipse-temurin:*-jre-jammy` doesn't ship `curl`/`wget` by default, and a `HEALTHCHECK` that
  can't run its check command is worse than none - it reports the container unhealthy
  regardless of whether the app actually is.
- **`docker-compose.yml`'s `app` service depends on all three infra services being
  `service_healthy`**, not just started - Module 3's/5's/19's DB- and Redis-touching endpoints
  would otherwise be racing an unready dependency on a fresh `docker compose up`.

## 2. Architecture

```mermaid
flowchart TB
    subgraph compose["docker compose up"]
        App["app<br/>(this Dockerfile)"]
        PG[("postgres<br/>pgvector/pgvector:pg17")]
        Redis[("redis<br/>redis:7-alpine")]
        Ollama[("ollama<br/>ollama/ollama")]
    end
    App -- "depends_on: service_healthy" --> PG
    App -- "depends_on: service_healthy" --> Redis
    App -- "depends_on: service_healthy" --> Ollama
    Docker["Docker HEALTHCHECK<br/>(Dockerfile)"] -.-> App
    Compose["compose healthcheck:"] -.-> App
    App -- "GET /actuator/health/readiness" --> Self["Spring Boot Actuator<br/>readiness probe"]
```

## 3. Sequence diagram

### Container startup and health

```mermaid
sequenceDiagram
    participant D as Docker/Compose
    participant App as app container
    participant Boot as Spring Boot

    D->>App: docker compose up
    App->>Boot: java -jar app.jar (SPRING_PROFILES_ACTIVE=prod)
    Boot->>Boot: apply prod profile - ECS JSON logs, Swagger disabled, INFO logging
    Boot-->>App: context refreshed, Tomcat listening on 8080
    loop every 15s (HEALTHCHECK / compose healthcheck)
        D->>App: curl -sf /actuator/health/readiness
        App->>Boot: readiness probe
        alt ready
            Boot-->>App: 200 {"status":"UP"}
            App-->>D: exit 0 (healthy)
        else not ready
            Boot-->>App: 503
            App-->>D: exit 1 (unhealthy, retried)
        end
    end
```

## 4. What's new on disk

| File | Responsibility |
|---|---|
| [`Dockerfile`](../../Dockerfile) | Multi-stage build (Maven-wrapper build stage → slim JRE runtime stage), non-root user, container `HEALTHCHECK` |
| [`.dockerignore`](../../.dockerignore) | Keeps `target/`, docs, and VCS metadata out of the build context |
| [`docker-compose.yml`](../../docker-compose.yml) | New `app` service alongside the existing `postgres`/`redis`/`ollama` infra services |
| [`.env.example`](../../.env.example) | Every environment variable the app reads, documented, no hardcoded secrets |
| [`application.yml`](../../src/main/resources/application.yml) | `management.endpoint.health.probes.enabled`, `/actuator/info` content, and the new `prod` profile block |
| [`exception/GlobalExceptionHandler.java`](../../src/main/java/com/rajeshkawali/exception/GlobalExceptionHandler.java) | Fixed to return a real `404` for `NoResourceFoundException` instead of a `500` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 5. Running the full stack

```bash
cp .env.example .env   # fill in ANTHROPIC_API_KEY at minimum
docker compose up -d
curl http://localhost:8080/actuator/health/readiness
```

## 6. Verification

Live-tested everything reachable without an actual `docker build` (Docker Desktop's daemon
wasn't running in this environment - `docker info` succeeded for the client but failed to
reach the engine, so `docker compose up`/`docker build` weren't executed here; the Dockerfile
and compose file were reviewed carefully instead, and every Spring-side piece they depend on
*was* live-verified running the plain jar):

- `GET /actuator/health` → `{"groups":["liveness","readiness"],"status":"UP"}`.
- `GET /actuator/health/readiness` and `/actuator/health/liveness` → both `200 {"status":"UP"}`
  (the exact endpoint both the Dockerfile `HEALTHCHECK` and compose `app.healthcheck` call).
- `GET /actuator/info` → `{"app":{"name":"Enterprise AI Playground", ..., "active-chat-provider":"anthropic"}}`.
- Restarted with `--spring.profiles.active=prod`: log output switched to structured ECS JSON
  (confirmed real JSON lines with `@timestamp`/`log.level`/`service.name`/`ecs.version` fields
  in the console); `GET /swagger-ui.html` and `/v3/api-docs` correctly stopped resolving.
- Found and fixed the `NoResourceFoundException` → `500` bug (§1) while verifying the
  `prod`-profile Swagger-disable behavior; re-tested after the fix → correct `404`.
- Full test suite re-run after every change in this module: no regressions.
- `docker-compose.yml` and `application.yml` both parsed as syntactically valid YAML
  (`yaml.safe_load`/`safe_load_all`); the app also successfully parsing and applying the new
  multi-document `prod` profile block at runtime is itself strong evidence the YAML is well-formed.
