# Category Status Filter and Reactivation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let administrators filter categories by active, inactive, or all status, and reactivate inactive categories without losing their place in the hierarchy.

**Architecture:** Keep `CategoriaServicio.arbol()` active-only for medicine and parent selectors, and add a full-tree read for category management. The management view will render status-matching nodes plus ancestors needed for hierarchy context; activation is audited and blocked when the category's parent is inactive.

**Tech Stack:** Java 25, Spring MVC, Thymeleaf, PostgreSQL, JUnit 5, Mockito, Maven.

**Spec:** User-approved category-management recommendations in the conversation on 2026-11-28.

## Global Constraints

- The category table already has an `activo` flag, `listarTodas()`, and `actualizarEstado()`; do not add a schema migration.
- Default the management filter to active categories to preserve current behavior.
- Offer `ACTIVAS`, `INACTIVAS`, and `TODAS` filters only to administrators; force active-only results for other authorized read-only roles.
- Show ancestor rows as context when an inactive category is in the result, but count only categories matching the selected filter.
- Do not offer inactive categories as parents or medicine categories.
- Reactivation is idempotent for already-active categories; reject activation when its parent is inactive and ask the administrator to reactivate the parent first.
- Audit successful reactivation with the existing `AccionAuditoria.ACTIVAR`; preserve existing deactivation constraints.

## Review Focus

- An inactive child can have an active parent; the inactive filter must retain that parent as context and exclude it from the result count.
- An active child cannot be rendered below an inactive parent; test that reactivation is blocked until the parent is active.
- Existing medicine/parent selectors must remain active-only; test their data source after adding the full management tree.
- A reactivation request for an already active category must not create duplicate state changes or audit entries.
- Read-only roles must not expose inactive categories by supplying a query parameter manually.

---

### Task 1: Add a full category tree and audited activation service

**Files:**
- Modify: `src/main/java/com/farmacia/service/CategoriaServicio.java`
- Modify: `src/test/java/com/farmacia/service/CategoriaServicioTest.java`

**Interfaces:**
- Produces `CategoriaServicio.arbolCompleto()` for all categories; existing `arbol()` remains active-only.
- Produces `CategoriaServicio.activar(Integer id)`; it throws `IllegalArgumentException` when the category does not exist or its parent is inactive.

- [ ] **Step 1: Add failing service tests** for `arbolCompletoIncluyeCategoriasInactivas`, `arbolSigueIncluyendoSoloCategoriasActivas`, `activarInactivaConPadreActivoAudita`, `activarConPadreInactivoFalla`, `activarCategoriaInexistenteFalla`, and `activarCategoriaActivaNoDuplicaAuditoria`.
- [ ] **Step 2: Run `.\mvnw.cmd "-Dtest=CategoriaServicioTest" test`** and confirm the new service behavior is missing.
- [ ] **Step 3: Refactor tree construction** so `arbol()` builds from `listarActivas()` and `arbolCompleto()` builds from `listarTodas()`, without changing existing consumers.
- [ ] **Step 4: Implement `activar(Integer id)`**: return without changes when already active; otherwise require an active parent when `idPadre` is non-null, set `activo=true`, and record `AccionAuditoria.ACTIVAR`.
- [ ] **Step 5: Run `.\mvnw.cmd "-Dtest=CategoriaServicioTest" test`** and expect all service tests to pass.
- [ ] **Step 6: Commit the service change** with message `feat: add category reactivation service` and the required Copilot co-author trailer.

### Task 2: Add status filtering and lifecycle controls to the category page

**Files:**
- Modify: `src/main/java/com/farmacia/controller/CategoriaControlador.java`
- Modify: `src/main/resources/templates/categorias/arbol.html`
- Modify: `src/test/java/com/farmacia/controller/CategoriaControladorTest.java`

**Interfaces:**
- Management query parameter `estado` accepts `ACTIVAS`, `INACTIVAS`, or `TODAS`; it defaults to `ACTIVAS`.
- Adds administrator-only `POST /categorias/{id}/activar`, redirecting to the active filter with a success or error flash message.
- The view receives the full `arbol`, the active-only `arbolActivas` for the create modal, matching category IDs, visible IDs including context ancestors, and per-ID status.

- [ ] **Step 1: Add failing controller tests** for default active filtering, inactive filtering with active ancestor context, all-status filtering, result counts excluding context ancestors, administrator-only filter controls, read-only users receiving active-only results even with `estado=INACTIVAS`, and activation success/error redirects.
- [ ] **Step 2: Run `.\mvnw.cmd "-Dtest=CategoriaControladorTest" test`** and confirm the new filter and activation assertions fail.
- [ ] **Step 3: Extend the category GET handler** to accept the three `estado` values, use the complete tree for display, keep an active-only tree for the parent selector, calculate matching/visible IDs, and restrict non-administrator results to active categories.
- [ ] **Step 4: Add the activation POST handler** and preserve existing authorization through the current administrator-only `/categorias/**` rule.
- [ ] **Step 5: Update the category template** with administrator-only status controls, status badges, context-only ancestor rows, activation buttons for inactive categories, and existing deactivation/edit actions only on matching category rows.
- [ ] **Step 6: Run `.\mvnw.cmd "-Dtest=CategoriaControladorTest,CategoriaServicioTest" test`** and expect all tests to pass.
- [ ] **Step 7: Run final verification** with `.\mvnw.cmd test` and `git diff --check`; expect the complete suite to pass with no whitespace errors.
- [ ] **Step 8: Commit the controller and UI change** with message `feat: filter and reactivate categories` and the required Copilot co-author trailer.
