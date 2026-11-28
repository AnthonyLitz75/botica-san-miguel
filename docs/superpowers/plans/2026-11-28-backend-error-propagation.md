# Backend Error Propagation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stop presenting backend failures as valid alert totals or unpaginated user listings.

**Architecture:** Let unexpected alert-count failures propagate from shared navigation setup. Make the user listing depend only on its paginated service result; do not swallow query failures or retry with unbounded listing methods.

**Tech Stack:** Java 25, Spring MVC, Spring Boot, JUnit 5, Mockito, MockMvc.

**Spec:** User-approved follow-up to the backend review: remove the `0` fallback when alert counting fails and remove the user-list fallback that loads all records after pagination fails.

## Global Constraints

- Do not turn unexpected database/service failures into success-shaped data.
- Preserve normal navigation behavior when the optional alert service is absent.
- Keep user-list results paginated, including when a page has no rows.
- Catch only expected validation errors where the existing controller contract requires them.

## Review Focus

- Alert counting throws: the navigation advice must propagate the original failure rather than adding `totalAlertas = 0`; test in `NavegacionCompartidaTest`.
- Optional alert service is absent: navigation setup must retain its existing optional-injection behavior; test in `NavegacionCompartidaTest`.
- Paginated user query throws: the request must fail and must not call an unpaginated listing method; test in `UsuarioControladorTest`.
- A valid paginated result with zero rows: render an empty page without querying all users; test in `UsuarioControladorTest`.
- A valid non-empty paginated result: preserve existing page, total, and page-count attributes; retain the existing pagination test.

---

### Task 1: Propagate shared navigation alert-count failures

**Files:**
- Modify: `src/main/java/com/farmacia/controller/NavegacionCompartida.java`
- Create: `src/test/java/com/farmacia/controller/NavegacionCompartidaTest.java`

**Interfaces:**
- Consumes: `AlertaInventarioServicio.totalAlertasActivas(): int`.
- Produces: `NavegacionCompartida.configurarNavegacion(Model, Authentication)` adds the count when the optional service exists and lets service exceptions propagate.

- [x] **Step 1: Write failing tests** proving `IllegalStateException` from `totalAlertasActivas()` propagates and a missing optional service does not fail navigation setup.
- [x] **Step 2: Run** `.\mvnw.cmd "-Dtest=NavegacionCompartidaTest" test`; confirm the propagation case fails because the current advice masks the exception.
- [x] **Step 3: Remove** the broad catch that replaces the failed count with zero; leave optional-service behavior unchanged.
- [x] **Step 4: Run** `.\mvnw.cmd "-Dtest=NavegacionCompartidaTest" test`; expect both cases to pass.

### Task 2: Remove unbounded fallback from user listing

**Files:**
- Modify: `src/main/java/com/farmacia/controller/UsuarioControlador.java`
- Modify: `src/test/java/com/farmacia/controller/UsuarioControladorTest.java`

**Interfaces:**
- Consumes: `UsuarioServicio.listarParaListado(String usuario, int pagina): UsuariosPaginados`.
- Produces: `GET /usuarios` renders only the paginated result; service failures propagate and empty pages remain empty.

- [x] **Step 1: Add failing tests** proving a paginated-service failure is not replaced by `listarParaListado(String)` or `listar(String)`, and an empty paginated result makes no unpaginated calls. Update existing listing tests to stub the paginated method.
- [x] **Step 2: Run** `.\mvnw.cmd "-Dtest=UsuarioControladorTest" test`; confirm the fallback-related assertions fail.
- [x] **Step 3: Remove** the broad catch and both unpaginated fallback branches. Read the page, total, and page count directly from the returned `UsuariosPaginados`.
- [x] **Step 4: Run** `.\mvnw.cmd "-Dtest=UsuarioControladorTest" test`; expect all controller cases to pass.

### Task 3: Full verification

**Files:**
- Verify all files changed by Tasks 1–2.

- [x] **Step 1: Run** `.\mvnw.cmd test`; expect the complete suite and coverage checks to pass.
- [x] **Step 2: Run** `git diff --check`; expect no whitespace errors.
- [x] **Step 3: Inspect** the final diff and preserve unrelated existing workspace changes.
