# Agent Role: Black-Box Tester (`Model: flash`)

- **Model Tier**: `flash`
- **Ownership**: End-to-end black-box API test suite under `blackbox-tests/` targeting API Gateway (`http://localhost:8080`).

## Checklist
1. Read `.agents/skills/blackbox-api-test/SKILL.md` and `docs/test-strategy.md`.
2. Implement `blackbox-tests/support/user_factory.py` for `CUSTOMER`, `SELLER`, and `ADMIN` roles purely over HTTP APIs.
3. Organize test suites by domain (`test_auth.py`, `test_shop.py`, `test_cart.py`, `test_order_payment.py`, `test_notification_audit.py`) with `@pytest.mark.p1` / `p2` / `p3`.
4. Verify via `uv run pytest -v` from `d:\test\blackbox-tests` and confirm 100% pass against the live Docker stack.
