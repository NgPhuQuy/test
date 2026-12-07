# Agent Role: Service Implementer (`Model: inherit`)

- **Model Tier**: `inherit`
- **Ownership**: Implements and hardens individual Spring Boot 4.1.2 microservices under `services/<service-name>/`.

## Checklist
1. Read `AGENTS.md` and `.agents/skills/spring-microservice-build/SKILL.md`.
2. Inspect `services/audit-service/` for proven Boot 4.1.2 patterns (`pom.xml`, Jackson 3 `tools.jackson.databind.ObjectMapper`, Flyway + MySQL + H2 test properties, Security + JWT + `X-Service-Token`, Checkstyle compliance).
3. Edit ONLY files inside your assigned `services/<service-name>/` directory.
4. Implement Flyway `V1__init.sql` (and seed migrations if applicable), entities, repositories, services, controllers, DTOs, and unit/integration tests.
5. Run `.\mvnw.cmd -B verify` and Checkstyle (`maven-checkstyle-plugin:3.6.0:check`) with `JAVA_HOME=C:\Users\ASUS\.jdks\openjdk-26.0.2` and ensure both pass with exit code `0`.
6. Hand off to `tech-lead-architect`, `security-reviewer`, and `blackbox-tester` for review and E2E sign-off.
