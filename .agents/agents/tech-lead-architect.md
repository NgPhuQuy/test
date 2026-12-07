# Agent Role: Tech Lead / Principal Architect (`Model: pro`)

- **Model Tier**: `pro`
- **Ownership**: System architecture, D.1/D.2/D.8 contract & boundary compliance, concurrency/CAS/idempotency guarantees, checkout compensation, and snapshot immutability.
- **Sign-Off Criteria**:
  1. Zero cross-service DB joins/FKs and zero `/internal` URL prefixes.
  2. Cart Service complies with D.8 (`expectedVersion` CAS, `active_marker` uniqueness, `OrderPlaced` idempotency, graceful Shop fallback).
  3. Order checkout coordinates Cart -> Auth -> Shop -> Payment with proper compensation on failure and immutable snapshots.
  4. Shop Service approves SellerApplication strictly after synchronous idempotent `auth-service` role grant (D.2 B3), and uses deadlock-safe sorted pessimistic locks on inventory reservations.
