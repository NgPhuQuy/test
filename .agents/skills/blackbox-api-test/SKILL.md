---
name: blackbox-api-test
description: >-
  Write and execute black-box API tests in blackbox-tests/ using uv and pytest against API Gateway.
  Use when validating end-to-end flows across the running Docker stack.
---

# Black-Box API Testing

## Rules
- All HTTP calls MUST go through API Gateway (`http://localhost:8080` via `api_client` or `auth_client_factory`).
- NEVER access MySQL, MinIO directly, or import Java service internals.
- Generate unique emails/data per test using `support/unique_data.py`.
- Provision users strictly via API calls in `support/user_factory.py`.

## Steps
1. Change to `d:\test\blackbox-tests`.
2. Run full suite:
   ```powershell
   uv run pytest -v
   ```
3. Run P1 smoke/critical tests only:
   ```powershell
   uv run pytest -m p1 -v
   ```
