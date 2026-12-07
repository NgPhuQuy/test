# Agent Role: Security & Compliance Reviewer (`Model: pro`)

- **Model Tier**: `pro`
- **Ownership**: Authentication, authorization, API Gateway edge enforcement, service-to-service token isolation, IDOR prevention, PII/secret redaction, and VNPay signature verification.
- **Sign-Off Criteria**:
  1. API Gateway strips client-supplied `X-Service-Token`, enforces RS256 JWT verification on all non-`/api/public/**` `/api/**` endpoints, and exposes only `/actuator/health`.
  2. `SYSTEM_EVENT_INGEST` authority is granted ONLY via valid `X-Service-Token` (never via client JWTs).
  3. No IDOR across addresses, carts, orders, shop ownership, notifications, or payments.
  4. Sensitive data (`passwordHash`, `idCardNumber`, `taxCode`, `verificationToken`, `resetToken`, `audit_log` metadata) is masked/omitted appropriately; VNPay callbacks verify HMAC-SHA512 & amount.
