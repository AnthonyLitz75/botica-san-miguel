# Secure Production Configuration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the `prod` profile the safe Docker default, secure session cookies, prevent demo profiles from running alongside production, and retain the same-origin CORS policy.

**Architecture:** Add a dedicated production properties file for secure cookies and canonical Flyway migrations. Register an early startup initializer that rejects `prod` combined with `dev` or `demo`; make the production Docker image activate `prod` by default. Keep CORS disabled because the user confirmed that the UI and backend are same-origin, and document this deployment contract.

**Tech Stack:** Spring Boot configuration, Spring profiles, Docker, JUnit, Spring Boot Test.

**Spec:** Current conversation decisions: production activates Spring profile `prod`; the `demo` profile must not run in production; the UI is same-origin; HTTPS terminates outside Spring at an unspecified platform/proxy layer.

## Global Constraints

- Production profile name is `prod`.
- Production session cookies must use `Secure` and `HttpOnly`.
- Production Flyway locations are limited to `classpath:db/migration`.
- Activating `prod` together with `dev` or `demo` must fail before migrations execute.
- Do not enable CORS or add an origin allowlist for the confirmed same-origin application.
- Do not add dependencies or commit production secrets.

## Review Focus

- A production profile must set both cookie flags and must not inherit demo Flyway locations; test the loaded production properties.
- Mixed `prod` + `dev` or `prod` + `demo` profiles must fail at startup before database migration; test both invalid combinations.
- `prod` alone and `demo` alone must remain valid profiles; test both.
- A cross-origin preflight from an unapproved origin must not receive `Access-Control-Allow-Origin`; test the same-origin-only policy.
- The production Docker image must activate `prod` by default; verify the runner-stage environment setting and the documented deployment command.

---

### Task 1: Enforce a secure production Spring profile

**Files:**
- Create: `src/main/resources/application-prod.properties`
- Create: `src/main/java/com/farmacia/config/PerfilProduccionSeguro.java`
- Modify: `src/main/java/com/farmacia/FarmaciaAedApplication.java`
- Create: `src/test/java/com/farmacia/config/PerfilProduccionSeguroTest.java`

**Interfaces:**
- Produces `PerfilProduccionSeguro implements ApplicationContextInitializer<ConfigurableApplicationContext>` and rejects active profile combinations containing `prod` with either `dev` or `demo`.
- Production properties set `server.servlet.session.cookie.secure=true`, `server.servlet.session.cookie.http-only=true`, and `spring.flyway.locations=classpath:db/migration`.

- [x] **Step 1: Write production-profile tests.** In `PerfilProduccionSeguroTest`, add tests named `rejectsProdWithDemo`, `rejectsProdWithDev`, `allowsProdAlone`, `allowsDemoAlone`, and `prodPropertiesSetSecureCookiesAndMigrationLocation`. Load `application-prod.properties` with `ConfigDataApplicationContextInitializer` and assert the exact `true`, `true`, and `classpath:db/migration` values.
- [x] **Step 2: Run the tests and verify the conflicting-profile cases fail.** Run: `mvn '-Dtest=PerfilProduccionSeguroTest' '-Djacoco.skip=true' test`.
- [x] **Step 3: Implement and register the early profile guard.** Add `PerfilProduccionSeguro` and register it with the `SpringApplication` before `run(args)` so profile conflicts fail before Flyway.
- [x] **Step 4: Add `application-prod.properties`.** Set both cookie flags to `true` and limit Flyway locations to `classpath:db/migration`.
- [x] **Step 5: Verify the profile properties and guard.** Run `mvn '-Dtest=PerfilProduccionSeguroTest' '-Djacoco.skip=true' test`; expect all five profile and property cases to pass.

### Task 2: Make production deployment defaults explicit

**Files:**
- Modify: `Dockerfile`
- Modify: `README.md`
- Modify: `src/test/java/com/farmacia/seguridad/MatrizRutasTest.java`

**Interfaces:**
- Docker runtime defaults `SPRING_PROFILES_ACTIVE` to `prod`.
- Documentation states that the application is same-origin and does not enable CORS; any future cross-origin client requires an explicit reviewed origin allowlist.

- [x] **Step 1: Add a CORS regression test.** In `MatrizRutasTest`, add `externalOriginPreflightDoesNotReceiveCorsAccessControlHeaders`, issuing an unauthenticated `OPTIONS` preflight with an external `Origin` and asserting that `Access-Control-Allow-Origin` is absent.
- [x] **Step 2: Run the regression test and verify the current same-origin policy.** Run: `mvn '-Dtest=MatrizRutasTest' '-Djacoco.skip=true' test`.
- [x] **Step 3: Set the production Docker default.** Add `ENV SPRING_PROFILES_ACTIVE=prod` to the final `runner` stage in `Dockerfile`.
- [x] **Step 4: Document production and CORS behavior.** Update `README.md` to identify `prod` as the production profile, explain that the Docker image selects it by default, state that demo/dev profiles must not be combined with it, and document the same-origin/no-CORS policy and HTTPS requirement for secure cookies.
- [x] **Step 5: Verify the final changes.** Run `mvn clean verify` and `git diff --check`; expect all tests and existing quality gates to pass.
