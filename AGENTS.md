# EeasyShopping Engineering Rules (AGENTS.md)

## Stack & Toolchain
- **Java / Spring Boot**: Spring Boot `4.1.2`, Java `25` in `pom.xml` (Docker uses `eclipse-temurin:25-jdk` / `25-jre`).
- **Local Maven JDK**: Default Windows `java` on PATH is 1.8. ALWAYS set in PowerShell before running `mvnw.cmd`:
  `$env:JAVA_HOME = "C:\Users\ASUS\.jdks\openjdk-26.0.2"; $env:Path = "$env:JAVA_HOME\bin;$env:Path"`
- **Spring Boot 4.1.2 Specifics**:
  - Web starter: `org.springframework.boot:spring-boot-starter-webmvc` (NOT `-web`).
  - Flyway: MUST include BOTH `org.springframework.boot:spring-boot-starter-flyway` and `org.flywaydb:flyway-mysql`.
  - Jackson 3: Use `tools.jackson.databind.ObjectMapper` / `tools.jackson.core.type.TypeReference` (annotations remain `com.fasterxml.jackson.annotation.*`).
  - Spring Cloud BOM (`api-gateway`): `org.springframework.cloud:spring-cloud-dependencies:2025.1.5` with `spring-cloud-starter-gateway-server-webmvc`.
- **Database & Tests**:
  - Production/Docker (`src/main/resources/application.properties`): MySQL 8.4, `spring.jpa.hibernate.ddl-auto=none`, `spring.jpa.open-in-view=false`, Flyway enabled.
  - Unit/Context Tests (`src/test/resources/application.properties`): H2 in MySQL mode (`jdbc:h2:mem:testdb;MODE=MySQL;DB_CLOSE_DELAY=-1`), `spring.flyway.enabled=false`, `spring.jpa.hibernate.ddl-auto=create-drop`. Add `com.h2database:h2` in `test` scope.
  - No cross-service DB joins or foreign keys. Use `CHAR(36)` UUIDs, `DECIMAL(12,2)` / `BigDecimal` for money (VND), `Asia/Ho_Chi_Minh` (UTC+7) `LocalDateTime`, and soft-delete (`deleted_at DATETIME NULL`).

## Checkstyle (CI Gate — `config/checkstyle/checkstyle.xml`)
- Applies to BOTH `src/main` and `src/test`.
- NO star imports (`import x.*;`), NO unused or redundant imports, NO redundant modifiers (`public` on interface methods).
- ALWAYS wrap `if`/`else`/`for`/`while` bodies in `{ ... }`. NO empty blocks `{}`.
- `UpperEll` (`1L` not `1l`). Naming: `PascalCase` types, `camelCase` methods/fields/params/locals, `UPPER_SNAKE_CASE` constants (use `LOG` not `log` for `static final Logger`, or use `@Slf4j`), lowercase packages.
- Note for PowerShell 5.1: quote `-D...` flags with dots (e.g. `"-Dcheckstyle.includeTestSourceDirectory=true"`).

## Cross-Cutting Contracts (D.1, D.2, D.8)
- **URL Convention**: Public endpoints MUST live under `/api/public/*`. All other `/api/*` endpoints require auth/permissions. NEVER use `/internal` URL prefix.
- **Error Response (`ApiErrorResponse`)**: `{ "status": <int>, "error": "<CODE>", "message": "<text>", "timestamp": "<ISO-8601>" }`.
  Codes: `400 -> INVALID`, `401 -> UNAUTHORIZED`, `403 -> FORBIDDEN`, `404 -> NOT_FOUND`, `409 -> CONFLICT`, `422 -> UNPROCESSABLE_ENTITY`, `500 -> INTERNAL_SERVER_ERROR`, `503 -> SERVICE_UNAVAILABLE`.
- **Correlation ID**: Header `X-Correlation-Id` (read/generate in `OncePerRequestFilter`, store in MDC, return on response, forward on outbound `RestClient` calls).
- **Auth & Service-to-Service**:
  - RS256 JWT signed by `auth-service` (`sub`, `iss=eeasyshopping-auth`, `iat`, `exp`, `jti`, `email`, `emailVerified`, `roles`, `permissions`). Verified via `JWT_PUBLIC_KEY_BASE64`.
  - Internal service token header `X-Service-Token` (`SERVICE_AUTH_TOKEN`) grants `SYSTEM_EVENT_INGEST` authority ONLY (never granted to client JWTs; stripped at `api-gateway`).

## Team Roles & Model Allocation
| Role | Agent File | Model Tier | Responsibility |
|---|---|---|---|
| Tech Lead / Architect | `.agents/agents/tech-lead-architect.md` | `pro` | Architecture, D.1/D.2/D.8 boundaries, concurrency, idempotency, checkout compensation |
| Security Reviewer | `.agents/agents/security-reviewer.md` | `pro` | Gateway edge filters, RBAC, `X-Service-Token` isolation, IDOR, PII/secret redaction, VNPay HMAC |
| Service Implementer | `.agents/agents/service-implementer.md` | `inherit` | Spring Boot 4.1.2 microservice implementation, Flyway migrations, unit tests, Checkstyle |
| DevOps / CI Engineer | `.agents/agents/devops-engineer.md` | `flash` | Docker Compose, `.env.example`, Flyway-JPA schema alignment, `.github/workflows/ci.yml` |
| Black-Box QA Tester | `.agents/agents/blackbox-tester.md` | `flash` | End-to-end HTTP API tests via Gateway in `blackbox-tests/` (`uv run pytest -v`) |

