# Render Rate Limiting Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add shared, production rate limits for login and API traffic on Render and document the trusted-proxy requirements.

**Architecture:** Add a Spring Security filter backed by Redis atomic counters, with a separate fixed-window bucket per client IP and protected route group. Enable it only in `prod`; use Render Key Value through `REDIS_URL`, and fail closed with `503` if the store is unavailable. Keep forwarded-header processing for Render's load balancer and document that the app must remain reachable only through Render's public entry point.

**Tech Stack:** Java 25, Spring Boot 4.1.2, Spring Security, Spring Data Redis, JUnit.

**Spec:** Current conversation decisions: production runs on Render; use Render Key Value/shared Redis for rate limiting; trust Render's proxy for client IPs. Render documents that its load balancer terminates TLS and forwards requests to the service over HTTP, and that the service port is not directly reachable from the public internet: https://render.com/docs/web-services. Render's managed DDoS protection does not define application request limits: https://render.com/docs/ddos-protection.

## Global Constraints

- Apply rate limits at the shared Redis-backed application layer; do not use per-process memory counters.
- Count `POST /login` attempts at 10 requests per client IP per 15 minutes.
- Count `/api/**` requests at 120 requests per client IP per 60 seconds.
- Return `429 Too Many Requests` with `Retry-After` when a bucket is exhausted.
- Return `503 Service Unavailable` for protected requests when Redis is unavailable; do not silently fail open.
- Bound Redis connection and command timeouts to one second so fail-closed responses do not wait indefinitely.
- Enable rate limiting only in `prod` and require `REDIS_URL` for the production runtime.
- Set `server.forward-headers-strategy=framework` only in `prod`; trust the Render load balancer there and do not expose the container port directly.
- Do not add a third-party proxy or database schema; use Render Key Value as the shared rate-limit store.

## Review Focus

- Requests from one client IP cannot exceed the limit, while a different IP has an independent bucket; test both route groups.
- `GET /login`, static assets, and non-API application routes are not rate limited; test that they do not consume Redis counters.
- An exhausted bucket returns 429 and a positive `Retry-After`; test exact status and header behavior.
- Redis connection failures return 503 for protected routes, not an unthrottled success; test the failure path.
- Production configuration requires `REDIS_URL`, while non-production startup and behavior remain unchanged; test profile-specific configuration.

---

### Task 1: Add shared rate limiting for production routes

**Files:**
- Modify: `pom.xml`
- Create: `src/main/java/com/farmacia/seguridad/LimiteSolicitudesFiltro.java`
- Create: `src/main/java/com/farmacia/seguridad/LimitadorSolicitudesRedis.java`
- Modify: `src/main/java/com/farmacia/config/SeguridadConfiguracion.java`
- Modify: `src/main/resources/application-prod.properties`
- Modify: `src/main/resources/application.properties`
- Test: `src/test/java/com/farmacia/seguridad/LimiteSolicitudesFiltroTest.java`
- Test: `src/test/java/com/farmacia/seguridad/LimitadorSolicitudesRedisIntegrationTest.java`
- Test: `src/test/java/com/farmacia/config/PerfilProduccionSeguroTest.java`

**Interfaces:**
- `LimitadorSolicitudesRedis.evaluar(String grupo, String ip, int limite, Duration ventana) -> DecisionLimite`; execute one atomic Redis operation that returns whether the request is allowed and the remaining wait in seconds.
- `DecisionLimite` carries `permitida` and `retryAfterSeconds`.
- `LimiteSolicitudesFiltro` protects only `POST /login` and `/api/**`, derives the client address from `HttpServletRequest.getRemoteAddr()`, and responds with 429 or 503 without invoking downstream filters when blocked.

- [x] **Step 1: Add failing tests.** Cover login and API thresholds, independent IP buckets, independent route groups, unprotected paths, 429 with `Retry-After`, Redis failure returning 503, and atomic shared counts against a Redis Testcontainer.
- [x] **Step 2: Run the focused tests and verify the missing filter/limiter behavior fails.** Run: `mvn '-Dtest=LimiteSolicitudesFiltroTest' '-Djacoco.skip=true' test`.
- [x] **Step 3: Add Spring Data Redis and the atomic limiter.** Add the Boot-managed Redis starter and implement the counter/window operation with a Redis Lua script so increment and expiry are atomic.
- [x] **Step 4: Add the production filter and wire it to both security chains.** Apply the limits of 10 `POST /login` requests per 15 minutes and 120 `/api/**` requests per 60 seconds per client IP; return 429 plus remaining-window `Retry-After`, and log Redis failures before returning 503.
- [x] **Step 5: Require Redis and trust forwarded headers only in production.** Configure `spring.data.redis.url=${REDIS_URL}`, one-second Redis connect/command timeouts, and `server.forward-headers-strategy=framework` in `application-prod.properties`; remove the forwarded-header strategy from `application.properties`. Test that the prod properties are set and non-production does not inherit forwarded-header processing.
- [x] **Step 6: Verify focused tests and production configuration.** Run: `mvn '-Dtest=LimiteSolicitudesFiltroTest,LimitadorSolicitudesRedisIntegrationTest,PerfilProduccionSeguroTest,MatrizRutasTest' '-Djacoco.skip=true' test`; expect every test to pass.

### Task 2: Document Render Key Value and trusted proxy setup

**Files:**
- Modify: `README.md`
- Modify: `src/main/resources/application.properties`

**Interfaces:**
- Production deployment requires the Render Key Value internal connection string in `REDIS_URL`.
- Render's load balancer remains the trusted source for forwarded client IP and HTTPS metadata; the app only enables forwarded-header processing in `prod`, and the service must remain behind Render's public entry point.

- [x] **Step 1: Document the required Render setup.** Explain how to provision Render Key Value, connect it to the web service using `REDIS_URL`, and configure the service so the app is reachable only through Render's load balancer.
- [x] **Step 2: Document the limits and failure behavior.** State the login/API thresholds, 429/`Retry-After` behavior, Redis-unavailable 503 behavior, and that Render's DDoS protection is not a substitute for application rate limiting.
- [x] **Step 3: Verify documentation and configuration consistency.** Confirm the documented variable, threshold values, and production-only forwarded-header trust match the configuration and implementation; run `git diff --check`.
