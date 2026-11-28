# Idempotent Sale Confirmation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ensure repeated or concurrent confirmations for one prepared cart return the same sale without consuming stock or recording movements twice.

**Architecture:** Give each prepared-cart version a server-generated UUID and expose it in the preparation response. Persist that UUID with the sale under a per-user unique constraint; claim it inside the sale transaction before stock updates. A replay with the same user, key, customer, and payment returns the original receipt, while a changed request or stale key is rejected.

**Tech Stack:** Java 25, Spring Boot, PostgreSQL, Flyway, JUnit 5, Testcontainers, browser ES modules.

**Spec:** User-approved recommendation in the conversation: durable database-backed idempotency key, same response on retry, reject key reuse with different request data, and verify concurrent confirmation performs one stock deduction.

## Global Constraints

- Keep sales, stock deductions, details, movements, and audit events atomic.
- Keep the prepared-cart key stable until the cart changes or its sale is confirmed; preserve it after confirmation to support retries.
- Enforce uniqueness in PostgreSQL; client-side button disabling is supplementary only.
- Do not rewrite existing migrations; add the next Flyway migration.

## Review Focus

- Simultaneous requests with the same key and sufficient stock return one sale and decrement stock once; test in `VentaConcurrenciaTransaccionalTest`.
- A retry after the first request committed and the session cart was cleared returns the original receipt; test in `VentaServicioPersistenciaTest`.
- Reusing a key with a different customer or payment method is rejected without touching stock; test in `VentaServicioPersistenciaTest`.
- A failed first transaction rolls back the idempotency claim so the unchanged cart can be retried; test in `VentaServicioPersistenciaTest`.
- A key from an earlier cart version cannot confirm a modified cart; test in `VentaControladorTest`.

---

### Task 1: Version prepared carts and carry the key through confirmation

**Files:**
- Modify: `src/main/java/com/farmacia/model/PreparacionVentaVista.java`
- Modify: `src/main/java/com/farmacia/service/PreparacionVentaServicio.java`
- Modify: `src/main/java/com/farmacia/dto/VentaConfirmacionFormulario.java`
- Modify: `src/main/java/com/farmacia/controller/VentaControlador.java`
- Modify: `src/main/resources/static/js/modulos/pos-api.js`
- Modify: `src/main/resources/static/js/preparacion-venta.js`
- Test: `src/test/java/com/farmacia/service/PreparacionVentaServicioTest.java`
- Test: `src/test/java/com/farmacia/controller/VentaControladorTest.java`
- Test: `src/test/java/com/farmacia/calidad/PreparacionVentaContenidoJsTest.java`

**Interfaces:**
- Produces: `PreparacionVentaVista.claveConfirmacion(): UUID`, a session-scoped token that changes after each successful cart mutation.
- Produces: `PreparacionVentaServicio.limpiarTrasConfirmar(String nombreUsuario)`, which empties the cart while preserving the confirmed key for retries.
- Produces: a required `UUID claveConfirmacion` in `VentaConfirmacionFormulario`; the controller passes both submitted and current-cart keys to the sale service.

- [x] **Step 1: Add failing tests** for key stability on reads, key rotation after cart mutations, preservation after confirmed clear, missing-key request validation, and stale-key rejection.
- [x] **Step 2: Run** `.\mvnw.cmd "-Dtest=PreparacionVentaServicioTest,VentaControladorTest,PreparacionVentaContenidoJsTest" test`; confirm the new cases fail.
- [x] **Step 3: Implement** the UUID lifecycle in the session-scoped preparation service, require and forward the UUID in the confirmation DTO/controller, and send the active key from the POS client. Preserve the same key across simultaneous clicks and retries; reset it only when the cart contents change.
- [x] **Step 4: Run** the same targeted test command; expect all tests to pass.

### Task 2: Persist idempotency and make sale confirmation atomic

**Files:**
- Create: `src/main/resources/db/migration/V9__venta_idempotencia.sql`
- Modify: `src/main/java/com/farmacia/repository/VentaRepositorio.java`
- Modify: `src/main/java/com/farmacia/service/VentaServicio.java`
- Test: `src/test/java/com/farmacia/service/VentaServicioPersistenciaTest.java`
- Test: `src/test/java/com/farmacia/service/VentaConcurrenciaTransaccionalTest.java`

**Interfaces:**
- Consumes: submitted key and current-cart key from Task 1.
- Produces: a transactionally persisted sale key, unique by `(id_usuario, clave_confirmacion)`, and a repository operation that returns either the newly claimed sale or the previously committed sale.

- [x] **Step 1: Add failing PostgreSQL integration tests** for same-key replay after cart clearing, changed customer/payment conflict, rollback releasing a failed claim, and two concurrent same-key confirmations with stock sufficient for both.
- [x] **Step 2: Run** `.\mvnw.cmd "-Dtest=VentaServicioPersistenciaTest,VentaConcurrenciaTransaccionalTest" test`; confirm the new cases fail.
- [x] **Step 3: Implement** a nullable UUID sale column and partial unique index in V9 to preserve historical rows. In `VentaServicio`, look up and validate an existing key before empty-cart checks; for a new key, atomically insert the sale claim before conditional lot deductions, and continue writing details, movement, and audit in the same transaction. On a unique-key race, return the existing sale only when user, customer, and payment match; otherwise raise a conflict.
- [x] **Step 4: Run** the same targeted test command; expect one persisted sale, one movement, one stock decrement, and the same receipt on replay.

### Task 3: Full verification

**Files:**
- Verify all files changed by Tasks 1–2.

- [x] **Step 1: Run** `.\mvnw.cmd test`; expect the complete suite and coverage checks to pass.
- [x] **Step 2: Run** `git diff --check`; expect no whitespace errors.
- [x] **Step 3: Inspect** the final diff and confirm no unrelated workspace changes were staged or reverted.
