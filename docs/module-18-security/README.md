# Module 18 — Security

Status: **implemented and live-verified, including a real bug found and fixed under testing.**

## 1. Explanation

Every endpoint built in Modules 1-17 stays exactly as documented: open, no auth header
required. Retroactively locking all of them down would contradict sixteen modules' worth of
"just curl it" documentation and regress the "each module is independently runnable" principle
this whole project follows. So this module adds a genuinely new, self-contained resource
family instead - `/api/v1/secure/**` - protected by two independent, real authentication
mechanisms, plus a secrets-management pattern used throughout its own code.

| Spec concept | Implementation |
|---|---|
| Spring Security | `SecurityConfig` - stateless `SecurityFilterChain`, CSRF disabled (pure JSON API, no cookies/forms), `/api/v1/secure/**` requires authentication, everything else `permitAll()` |
| JWT | `JwtService` (jjwt 0.11.5, HS256) issues tokens via `POST /api/v1/auth/token`; `JwtAuthenticationFilter` validates `Authorization: Bearer <token>` |
| API Keys | `ApiKeyAuthenticationFilter` validates `X-API-Key` against `app.security.api-keys`, a machine-to-machine alternative that needs no login step |
| Secrets Management | `JwtProperties`/`SecurityProperties` read every secret from environment variables with **no hardcoded fallback**; `GET /secure/secrets-status` reports which secrets are configured as booleans only, never the values |

### Design decisions

- **Only `/secure/**` is protected, not the whole API.** Applying auth globally now would
  silently break every previously-documented example in Modules 1-17. A new, clearly-scoped
  resource family demonstrates the mechanism (and is trivially extendable to more paths later)
  without a blast radius across sixteen other modules' worth of already-shipped documentation.
- **Missing JWT secret never falls back to a fixed value.** `JwtService` generates a random
  HS256 key for the process's lifetime if `app.security.jwt.secret` (`JWT_SECRET` env var) is
  unset, logging a clear warning that tokens won't survive a restart. That's the correct
  failure mode for a cryptographic secret - a known/predictable fallback would be a real
  vulnerability, whereas "tokens don't survive a restart" is just an inconvenience in a demo.
  The same reasoning applies to the demo password: `POST /auth/token` returns `503` if
  `DEMO_PASSWORD` isn't set, rather than accepting a hardcoded default credential.
- **`/secure/secrets-status` reports booleans, never values.** Even "is this secret set"
  is mildly sensitive (it tells a caller what's configured), so this endpoint sits behind the
  same auth as everything else under `/secure/**` rather than being left open - but it never
  serializes a raw secret under any circumstance.
- **A real bug found under testing**: `GlobalExceptionHandler`'s catch-all
  `@ExceptionHandler(Exception.class)` was intercepting `ResponseStatusException` before Spring
  could translate it, turning every `AuthController` rejection (wrong password → intended 401)
  into a generic `500`. `ResponseStatusException` is itself an `Exception`, so the broad
  handler matched it first. Fixed by adding a dedicated
  `@ExceptionHandler(ResponseStatusException.class)` that honors `ex.getStatusCode()`/
  `ex.getReason()` - a fix that benefits any future controller using `ResponseStatusException`,
  not just this module. See §7 for how this was caught.
- **The 401/403 JSON bodies are written by hand** (`SecurityConfig.writeJsonError`), the same
  pattern `RateLimitFilter` uses (Module 15) - Spring Security's exception handlers run in the
  filter chain, outside `@RestControllerAdvice`'s reach, and Module 15 already found that this
  app's classic (Jackson 2) `ObjectMapper` has no `JavaTimeModule` registered, so serializing
  `ApiError`'s `Instant timestamp` field through it silently 500s. Avoiding Jackson entirely in
  this path sidesteps that trap rather than repeating it.

## 2. Architecture

```mermaid
flowchart LR
    Client([Client])
    subgraph chain["SecurityFilterChain (stateless)"]
        JwtF["JwtAuthenticationFilter<br/>Authorization: Bearer ..."]
        ApiF["ApiKeyAuthenticationFilter<br/>X-API-Key: ..."]
    end
    Open["/api/v1/** (Modules 1-17)<br/>permitAll()"]
    Secure["/api/v1/secure/**<br/>authenticated()"]
    AuthC["AuthController<br/>/api/v1/auth/token"]
    JwtS["JwtService"]

    Client -- "any Module 1-17 call" --> Open
    Client -- "POST /auth/token" --> AuthC --> JwtS
    Client -- "GET /secure/*" --> chain
    JwtF -- "valid token" --> Secure
    ApiF -- "valid key" --> Secure
    chain -- "neither matched" --> Deny["401 (manual JSON, no Jackson)"]
```

## 3. Sequence diagram

### JWT issuance + authenticated call

```mermaid
sequenceDiagram
    actor U as Client
    participant A as AuthController
    participant J as JwtService
    participant S as SecurityFilterChain
    participant C as SecureDemoController

    U->>A: POST /auth/token {username, password}
    A->>A: compare against app.security.demo-user/demo-password
    alt credentials valid
        A->>J: issueToken(username)
        J-->>A: signed JWT (HS256)
        A-->>U: 200 {accessToken, tokenType, expiresInMinutes}
    else invalid
        A-->>U: 401 (ResponseStatusException -> GlobalExceptionHandler)
    end

    U->>S: GET /secure/whoami, Authorization: Bearer <token>
    S->>J: validateAndGetSubject(token)
    alt token valid
        J-->>S: subject
        S->>C: forward, Authentication populated
        C-->>U: 200 {principal, authorities, authMethod: "jwt"}
    else token invalid/expired
        S-->>U: 401 (hand-written JSON, no Jackson)
    end
```

## 4. REST API

| Method | Path | Auth | Body / Headers | Response |
|---|---|---|---|---|
| `POST` | `/auth/token` | none | `{ username, password }` | `200 TokenResponse` or `401`/`503` |
| `GET` | `/secure/whoami` | JWT or API key | `Authorization: Bearer <jwt>` or `X-API-Key: <key>` | `200 WhoAmIResponse` or `401` |
| `GET` | `/secure/secrets-status` | JWT or API key | same | `200 SecretsStatusResponse` (booleans only) |

## 5. Implementation

| File | Responsibility |
|---|---|
| [`security/JwtProperties.java`](../../src/main/java/com/rajeshkawali/security/JwtProperties.java), [`SecurityProperties.java`](../../src/main/java/com/rajeshkawali/security/SecurityProperties.java) | `@ConfigurationProperties` for JWT + API keys + demo credentials, all env-var-backed |
| [`security/JwtService.java`](../../src/main/java/com/rajeshkawali/security/JwtService.java) | Issues/validates HS256 JWTs; random key generation when unconfigured |
| [`security/JwtAuthenticationFilter.java`](../../src/main/java/com/rajeshkawali/security/JwtAuthenticationFilter.java), [`ApiKeyAuthenticationFilter.java`](../../src/main/java/com/rajeshkawali/security/ApiKeyAuthenticationFilter.java) | Populate `SecurityContext` from a Bearer JWT or an `X-API-Key` |
| [`security/SecurityConfig.java`](../../src/main/java/com/rajeshkawali/security/SecurityConfig.java) | `SecurityFilterChain` wiring, scope of what's protected, manual 401/403 JSON bodies |
| [`controller/AuthController.java`](../../src/main/java/com/rajeshkawali/controller/AuthController.java) | Demo-credential → JWT exchange |
| [`controller/SecureDemoController.java`](../../src/main/java/com/rajeshkawali/controller/SecureDemoController.java) | `/secure/whoami`, `/secure/secrets-status` |
| [`dto/security/*.java`](../../src/main/java/com/rajeshkawali/dto/security/) | `TokenRequest`, `TokenResponse`, `WhoAmIResponse`, `SecretsStatusResponse` |
| [`exception/GlobalExceptionHandler.java`](../../src/main/java/com/rajeshkawali/exception/GlobalExceptionHandler.java) | Fixed to translate `ResponseStatusException` correctly instead of the catch-all swallowing it into a 500 |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Verification

Fully live-tested end-to-end, since none of this requires a model call (same rationale as
Module 15's guardrails):

1. `GET /secure/whoami` with no credentials → **401**, correct hand-written JSON body.
2. `POST /auth/token` with a wrong password → found a real bug: returned **500** instead of
   401, because `GlobalExceptionHandler`'s `Exception.class` catch-all was intercepting
   `ResponseStatusException` before Spring's own handling ran. Fixed by adding an explicit
   `ResponseStatusException` handler (§1); re-tested → correct **401**.
3. `POST /auth/token` with correct demo credentials → **200**, valid JWT issued.
4. `GET /secure/whoami` with that JWT → **200**, `{"principal":"demo","authorities":"ROLE_USER","authMethod":"jwt"}`.
5. `GET /secure/secrets-status` with that JWT → **200**, correct booleans (no values).
6. `GET /secure/whoami` with a garbage bearer token → **401**.
7. `GET /structured-output/schema` (an existing Module 16 endpoint) called with **no**
   credentials → still **200**, confirming zero regression to any previously-open module.
8. `GET /secure/whoami` with `X-API-Key` set but no keys configured → **401** (fails closed).
9. Restarted with `app.security.api-keys=secret-key-123`: valid key → **200**,
   `{"principal":"api-key-client","authorities":"ROLE_SERVICE","authMethod":"api-key"}`.
10. Same restart, wrong key → **401**.

Full test suite re-run after both the initial implementation and the exception-handler fix:
no regressions.
