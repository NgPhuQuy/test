---
name: docker-compose-verify
description: >-
  Validate, build, start, and healthcheck the full EeasyShopping Docker Compose stack.
  Use when starting the backend services or verifying container health.
---

# Docker Compose Verification

## Steps
1. Run all commands from the repo root (`d:\test`).
2. Validate compose configuration:
   ```powershell
   docker compose config -q
   ```
3. Build and start all services cleanly (wait for healthchecks):
   ```powershell
   docker compose down -v
   docker compose up -d --build --wait
   ```
4. Verify container states (`minio-init` should be `Exited (0)`; all others `Up (healthy)`):
   ```powershell
   docker compose ps -a
   ```
5. If any container is unhealthy or exited unexpectedly, inspect logs:
   ```powershell
   docker compose logs --tail=100 <service-name>
   ```
