# Data Integrity Constraints Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Enforce customer documents, supplier RUCs, and normalized contact values at the PostgreSQL boundary without silently changing existing records.

**Architecture:** Add a versioned Flyway migration that first checks for incompatible legacy rows, then installs an immutable PostgreSQL RUC validator and `CHECK` constraints. Align service validation with the strict database rules and update only invalid test/demo fixtures; retain the existing optional-contact and unique-index behavior.

**Tech Stack:** PostgreSQL, Flyway, Java, Spring Boot JDBC, JUnit, Testcontainers.

**Spec:** Current conversation decision: enforce strict database integrity for DNI/RUC and normalized client/supplier contacts; reject the migration with affected row identifiers rather than rewriting invalid existing data. The user selected strict RUC validation for historical rows.

## Global Constraints

- Add a new migration; do not edit already-applied migrations V1–V10.
- RUCs must match the existing `ValidadorRucPeruano` rule: prefix `10`, `15`, `17`, or `20`, exactly 11 digits, and a valid check digit.
- Client documents must be either `DNI` with exactly 8 digits or `RUC` with a valid Peruvian check digit.
- Stored email values must be lowercase and trimmed; stored phone values must contain only 8 or 9 national digits. Both fields remain nullable.
- Do not delete, null, normalize, or otherwise rewrite legacy data in the new migration. Report invalid row IDs and abort before adding constraints.
- Keep email syntax validation in the existing form/service validation; the database constraint enforces canonical storage, not full RFC email parsing.
- Add no dependencies and preserve the existing partial unique indexes for contacts.

## Review Focus

- Invalid legacy data must stop V11 without changing rows; exercise a failing migration and verify the row values remain intact.
- Valid RUCs for each supported prefix must pass the SQL function; invalid prefixes and check digits must fail.
- Mismatched document type/number pairs, unknown document types, and non-digit or wrong-length values must fail at PostgreSQL.
- Null contacts remain accepted; blank, mixed-case/untrimmed email, and non-canonical or wrong-length phone values fail at PostgreSQL.
- Current service-normalized client and supplier forms must still persist, and contact uniqueness behavior must remain unchanged.

---

### Task 1: Add strict PostgreSQL data constraints and safe migration preflight

**Files:**
- Create: `src/main/resources/db/migration/V11__restricciones_integridad_datos.sql`
- Modify: `src/main/resources/db/demo/R__datos_demo.sql`
- Modify: `src/test/java/com/farmacia/repository/MigracionesFlywayTest.java`
- Modify: `src/test/java/com/farmacia/repository/EsquemaModeloPersistenciaTest.java`
- Create: `src/test/java/com/farmacia/support/RucDePrueba.java`
- Modify: database integration fixtures that insert suppliers or clients with invalid RUC/document/contact values:
  `src/test/java/com/farmacia/calidad/CicloCompletoPersistenciaTest.java`,
  `src/test/java/com/farmacia/calidad/InyeccionSqlRepositoriosIntegrationTest.java`,
  `src/test/java/com/farmacia/repository/AlertaInventarioRepositorioPersistenciaTest.java`,
  `src/test/java/com/farmacia/repository/MedicamentoRepositorioTest.java`,
  `src/test/java/com/farmacia/repository/MovimientoInventarioRepositorioTest.java`,
  `src/test/java/com/farmacia/repository/OrdenCompraRepositorioPersistenciaTest.java`,
  `src/test/java/com/farmacia/repository/ProveedorRepositorioTest.java`,
  `src/test/java/com/farmacia/repository/ReporteRepositorioPersistenciaTest.java`,
  `src/test/java/com/farmacia/repository/ZonaHorariaPersistenciaTest.java`,
  `src/test/java/com/farmacia/service/OrdenCompraServicioRecepcionPersistenciaTest.java`,
  `src/test/java/com/farmacia/service/OrdenCompraServicioTransaccionalTest.java`,
  and any additional direct SQL inserts revealed by the focused test run.

**Interfaces:**
- Produces PostgreSQL function `fn_ruc_peruano_valido(text) RETURNS boolean`, `IMMUTABLE`, implementing the same prefix, weighting, and check-digit calculation as `ValidadorRucPeruano.esValido`.
- Produces checks named `chk_proveedor_ruc_valido`, `chk_cliente_documento_valido`, `chk_cliente_correo_normalizado`, `chk_proveedor_correo_normalizado`, `chk_cliente_telefono_normalizado`, and `chk_proveedor_telefono_normalizado`.
- `RucDePrueba.generar()` returns a unique 11-digit RUC accepted by the Java validator for database integration fixtures.

- [x] **Step 1: Add failing PostgreSQL constraint tests.** In `EsquemaModeloPersistenciaTest`, assert that valid DNI/RUC and canonical or null contacts insert successfully, while invalid RUC check digits, unsupported document types, invalid DNI lengths, non-canonical emails, and malformed phone values throw `DataIntegrityViolationException`. Verify each RUC prefix supported by the Java validator.
- [x] **Step 2: Add a migration preflight regression test.** In `MigracionesFlywayTest`, migrate an isolated schema through V10, insert one invalid legacy row, then attempt V11. Assert migration failure identifies the table/row ID and leaves the original value untouched.
- [x] **Step 3: Make database fixtures compatible with the strict policy.** Implement and unit-check `RucDePrueba.generar()` against `ValidadorRucPeruano.esValido`; replace invalid RUCs in direct SQL test fixtures and the demo seed. Replace demo client RUC and any invalid DNI fixtures with valid values. Do not change production records in test setup.
- [x] **Step 4: Run the focused PostgreSQL tests before adding V11.** Run `mvn '-Dtest=EsquemaModeloPersistenciaTest,MigracionesFlywayTest,DatosDemostracionSeedTest' '-Djacoco.skip=true' test`; the new constraint/preflight assertions must fail because V11 is not present.
- [x] **Step 5: Implement V11.** Define `fn_ruc_peruano_valido(text)`; use a preflight `DO` block to collect invalid row identifiers for supplier RUC, client document pairs, emails, and phones, and raise an exception before adding any constraints if any are found. Do not modify those rows. After a clean preflight, add the named checks using the exact rules in Global Constraints.
- [x] **Step 6: Rerun the focused migration, schema, and demo tests.** Run `mvn '-Dtest=EsquemaModeloPersistenciaTest,MigracionesFlywayTest,DatosDemostracionSeedTest' '-Djacoco.skip=true' test`; expect all tests to pass and Flyway to apply V1–V11 to clean schemas.

### Task 2: Align service behavior with strict historical RUC enforcement

**Files:**
- Modify: `src/main/java/com/farmacia/service/ClienteServicio.java`
- Modify: `src/main/java/com/farmacia/service/ProveedorServicio.java`
- Modify: `src/test/java/com/farmacia/service/ClienteServicioValidacionTest.java`
- Modify: `src/test/java/com/farmacia/service/ProveedorServicioTest.java`
- Modify: `src/test/java/com/farmacia/service/ClienteServicioPersistenciaTest.java`

**Interfaces:**
- Client and supplier create/update paths must always validate RUCs with `ValidadorRucPeruano.esValido`; no unchanged-value exception for invalid historical RUCs remains after V11.
- Client lookup by document validates the same strict document rules as persistence, so an invalid legacy-format RUC cannot be treated as a supported lookup key.

- [x] **Step 1: Update service tests for strict RUC behavior.** Replace tests that preserve an invalid legacy RUC or search for one with tests asserting invalid RUCs fail on create, update (including unchanged values), and lookup. Keep valid unchanged-RUC update tests to ensure normal edits still work.
- [x] **Step 2: Run the focused service tests and verify the new strict cases fail.** Run `mvn '-Dtest=ClienteServicioValidacionTest,ProveedorServicioTest,ClienteServicioPersistenciaTest' '-Djacoco.skip=true' test`.
- [x] **Step 3: Remove legacy bypasses.** Make client document validation consistently enforce the checksum and remove the supplier update exception for unchanged RUCs. Keep existing normalization and field-specific validation errors.
- [x] **Step 4: Run the focused service and controller validation tests.** Run `mvn '-Dtest=ClienteServicioValidacionTest,ProveedorServicioTest,ClienteServicioPersistenciaTest,ClienteWebControladorTest,ProveedorControladorTest' '-Djacoco.skip=true' test`.
- [x] **Step 5: Run the complete verification suite.** Run `mvn clean verify`; expect all tests and existing coverage checks to pass with V11 enabled.
