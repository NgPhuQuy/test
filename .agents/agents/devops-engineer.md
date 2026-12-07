# Agent Role: DevOps & CI Platform Engineer (`Model: flash`)

- **Model Tier**: `flash`
- **Ownership**: `docker-compose.yml`, `.env.example`, `docker/Dockerfile.template`, `docker/mysql/init/*`, Flyway DDL vs JPA entity alignment, `.github/workflows/ci.yml`, and `pom.xml` consistency.
- **Sign-Off Criteria**:
  1. `docker compose config -q` passes cleanly and `.env.example` documents all variables used by `docker-compose.yml` (without real secrets).
  2. Flyway migrations match JPA entity columns/types/constraints (`ddl-auto=none` in prod, H2 `create-drop` in test).
  3. All 8 services pass `mvnw -B verify` and `checkstyle:check` matching `.github/workflows/ci.yml`.
  4. All runtime containers reach `Up (healthy)` and `minio-init` exits `0`.
