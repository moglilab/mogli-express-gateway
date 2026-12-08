# mogliEXPRESS Unified API Gateway

API Gateway and unified Authentication aggregator for **Intracity (`ftl-backend`)** and **Intercity (`intercity-ftl-backend`)**.

## Responsibilities

1. **Unified Auth Endpoints (`/gateway/api/v1/auth/*`):**
   - `POST /gateway/api/v1/auth/microsoft` (also `/login`, `/entra/login`): fans out the Microsoft Entra token in parallel to Intracity and Intercity `/api/v1/auth/microsoft`, returning only the sessions where the user has access.
   - `POST /gateway/api/v1/auth/refresh`: refreshes a specific project (`INTRACITY` or `INTERCITY`) session.
   - `POST /gateway/api/v1/auth/logout`: fans out logout to revoke active sessions in both backends.
2. **Non-Breaking Reverse Proxy Routes:**
   - `/intracity/**` -> strips `/intracity` and forwards to `ftl-backend` (`GATEWAY_INTRACITY_BASE_URL`)
   - `/intercity/**` -> strips `/intercity` and forwards to `intercity-ftl-backend` (`GATEWAY_INTERCITY_BASE_URL`)
   - Direct calls from the existing Intracity UI to `ftl-backend` remain completely unaffected.

## Run locally

```bash
./scripts/mvn-java21.sh spring-boot:run -Dspring-boot.run.profiles=local
```

## Build & Test

```bash
./scripts/mvn-java21.sh clean test
```
