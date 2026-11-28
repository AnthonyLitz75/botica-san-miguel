# Inventory Operation Idempotency Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prevent retries of partial purchase receipts, manual inventory exits, and initial-stock registrations from changing stock or creating movements more than once.

**Architecture:** Each rendered form receives a UUID operation key. PostgreSQL stores that key and a SHA-256 fingerprint on the inventory movement under a unique constraint; the service claims the movement row before changing stock, so a failed transaction releases the key and a replay can return the original result. Reusing a key with a different user, operation, or payload returns HTTP 409.

**Tech Stack:** Java, Spring Boot MVC/JDBC, PostgreSQL, Flyway, JUnit, Testcontainers.

**Spec:** Current conversation request to make inventory operation submissions idempotent; no separate specification file.

## Global Constraints

- Preserve the existing sale idempotency implementation and its `venta.clave_confirmacion` contract.
- Use the existing PostgreSQL/Flyway migration system; add no dependencies.
- Existing movement rows remain valid with null idempotency fields.
- A new form render gets a new UUID; form binding must reject a missing or malformed key rather than silently generating one.
- Same-key, same-payload retries return the original movement; same-key, different-payload submissions fail with HTTP 409 and perform no writes.
- Keep each operation's stock, movement details, and audit event inside its existing transaction.

## Review Focus

- Replaying a partial receipt while the order still has pending quantity returns the original movement and does not increment the lot again.
- Reusing a key with a changed quantity, lot, reason, user, or operation type returns 409 without stock changes.
- A new key permits a legitimate subsequent partial receipt or stock adjustment.
- A failure after claiming a key rolls back the claim and movement so a corrected retry can proceed.
- A request missing its form key is rejected before the service mutates inventory.

---

### Task 1: Persist and claim idempotent inventory movements

**Files:**
- Create: `src/main/resources/db/migration/V10__idempotencia_operaciones_inventario.sql`
- Create: `src/main/java/com/farmacia/service/HuellaOperacionInventario.java`
- Modify: `src/main/java/com/farmacia/repository/MovimientoInventarioRepositorio.java`
- Test: `src/test/java/com/farmacia/repository/MovimientoInventarioRepositorioTest.java`
- Test: `src/test/java/com/farmacia/service/HuellaOperacionInventarioTest.java`

**Interfaces:**
- Produces `MovimientoInventarioRepositorio.OperacionIdempotente(Integer idMovimiento, Integer idUsuario, String tipo, Integer idOrden, String motivo, String huella)`.
- Produces `Optional<Integer> registrarOperacionIdempotente(Integer idUsuario, Integer idOrden, String tipo, String motivo, UUID claveOperacion, String huella)`. Empty means the unique key was already claimed.
- Produces `Optional<OperacionIdempotente> buscarPorClaveOperacion(UUID claveOperacion)`.
- Produces `HuellaOperacionInventario.calcular(String tipo, Integer idUsuario, Integer idOrden, String motivo, List<String> campos)`, using SHA-256 and length-prefixed UTF-8 fields so delimiters in user text cannot cause ambiguous hashes.

- [x] **Step 1: Write repository and fingerprint tests.** Verify first claim inserts a movement and returns its ID, a repeated UUID does not insert a second movement, lookup returns the stored operation metadata, and changing any fingerprint field changes the digest.
- [x] **Step 2: Run the focused repository and fingerprint tests** to verify migrations, claims, lookup, and canonical hashing.
- [x] **Step 3: Add the database constraint and repository support.** V10 adds nullable `clave_operacion UUID` and `huella_operacion CHAR(64)` to `movimiento_inventario`, a unique constraint on `clave_operacion`, and a check requiring both fields to be null or both present. Insert with `ON CONFLICT (clave_operacion) DO NOTHING RETURNING id_movimiento`; preserve the existing non-idempotent insertion methods.
- [x] **Step 4: Implement canonical fingerprints and rerun the focused repository/helper tests.** Callers pass normalized operation fields; receipt details are sorted by `idDetalleOrden` before hashing.

### Task 2: Make manual exits and initial stock idempotent

**Files:**
- Modify: `src/main/java/com/farmacia/dto/SalidaInventarioFormulario.java`
- Modify: `src/main/java/com/farmacia/dto/SalidaDirectaFormulario.java`
- Modify: `src/main/java/com/farmacia/dto/ExistenciaInicialFormulario.java`
- Modify: `src/main/java/com/farmacia/controller/SalidaInventarioControlador.java`
- Modify: `src/main/java/com/farmacia/controller/ExistenciaInicialControlador.java`
- Modify: `src/main/java/com/farmacia/service/MovimientoInventarioServicio.java`
- Modify: `src/main/resources/templates/salidas/formulario.html`
- Modify: `src/main/resources/templates/salidas/formulario-directo.html`
- Modify: `src/main/resources/templates/inventario/existencias-iniciales.html`
- Test: `src/test/java/com/farmacia/service/MovimientoInventarioServicioTransaccionalTest.java`
- Test: `src/test/java/com/farmacia/service/ExistenciaInicialPersistenciaTest.java`
- Test: `src/test/java/com/farmacia/controller/SalidaInventarioControladorTest.java`
- Test: `src/test/java/com/farmacia/controller/ExistenciaInicialControladorTest.java`

**Interfaces:**
- Each form record carries a required `UUID claveOperacion`; GET handlers generate it once per rendered form and templates submit it as a hidden field.
- Direct-exit handling passes the same key from `SalidaDirectaFormulario` into `SalidaInventarioFormulario`.
- Inventory service uses Task 1 repository/fingerprint APIs. On an existing key it returns the prior movement ID only when user, operation type, and fingerprint match; otherwise it raises HTTP 409.

- [x] **Step 1: Add the required UUID fields and hidden form inputs.** Generate the key in each GET form model, preserve it when rendering validation errors, and ensure the direct-exit controller forwards it unchanged. Update direct Java/test form construction sites to provide explicit keys; do not generate missing keys in the service or DTO binding path.
- [x] **Step 2: Add transactional and controller tests, then run them.** Verify concurrent same-key manual-exit and initial-stock retries return the original movement ID and preserve one stock change and detail. Verify changed quantity, lot, reason, or user returns 409 without mutation; a new key permits a legitimate second operation; transaction failure rolls back the claim; and a missing key is rejected before the service is called.
- [x] **Step 3: Claim the movement before stock writes in `MovimientoInventarioServicio`.** For a new key, insert the keyed movement header before decrementing/incrementing the lot; transaction rollback removes it if later work fails. For a replay, return the existing movement before checking mutable stock or lot-accumulation state.
- [x] **Step 4: Run the focused service, persistence, and controller tests.** Confirm duplicate submissions produce one movement/detail and one stock change; changed payloads return 409; a fresh key still succeeds.

### Task 3: Make partial purchase receipts idempotent

**Files:**
- Modify: `src/main/java/com/farmacia/dto/RecepcionOrdenFormulario.java`
- Modify: `src/main/java/com/farmacia/controller/OrdenCompraControlador.java`
- Modify: `src/main/java/com/farmacia/service/OrdenCompraServicio.java`
- Modify: `src/main/resources/templates/ordenes-compra/recepcion.html`
- Test: `src/test/java/com/farmacia/service/OrdenCompraServicioTransaccionalTest.java`
- Test: `src/test/java/com/farmacia/service/OrdenCompraServicioRecepcionTest.java`
- Test: `src/test/java/com/farmacia/controller/OrdenCompraRecepcionControladorTest.java`

**Interfaces:**
- `RecepcionOrdenFormulario` carries a required `UUID claveOperacion`; the GET endpoint creates a new key and the form submits it unchanged.
- `OrdenCompraServicio.registrarRecepcion(Integer idOrden, String nombreUsuario, RecepcionOrdenFormulario formulario)` retains its current signature and return contract.

- [x] **Step 1: Add the required UUID to the receipt form and a hidden input.** Generate it in the GET handler, update direct Java/test form construction sites to provide explicit keys, and keep the existing JavaScript field-selection behavior unchanged.
- [x] **Step 2: Add integration and controller tests, then run them.** Submit the same partial receipt concurrently twice with the same key while pending quantity remains; assert one movement/detail and one lot increment. Verify changed details return 409; a different key permits another legitimate partial delivery; transaction failure rolls back the key; and a missing key is rejected before the service is called.
- [x] **Step 3: Claim or replay the keyed receipt before mutable state checks.** After service authorization and locking the order, detect a matching prior key before rejecting a now-completed order; for a new key, validate pending quantities, insert the movement header, then upsert lots and persist details, state, and audit in the same transaction.
- [x] **Step 4: Run the focused receipt and controller tests.** Confirm same-key replays return success without a second movement or stock increase, while a new key continues to support partial receipts.

### Task 4: Verify the integrated behavior

**Files:**
- Test: the focused service/repository/controller test classes from Tasks 1–3.

- [x] **Step 1: Run `mvn clean verify`.** Expected: build succeeds, all tests pass, and coverage checks are met.
- [x] **Step 2: Run `git diff --check`.** Expected: no whitespace errors.
