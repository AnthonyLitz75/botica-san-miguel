# Category Name Validation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reject obviously meaningless category names such as `ddsa232132132123` while preserving valid names with digits, and report category-parent errors on the correct field.

**Architecture:** Normalize category names in `CategoriaServicio` before validation, uniqueness checks, persistence, and auditing. Keep validation authoritative on the server, mirror name rules in both HTML forms, and use a field-aware exception so HTML and AJAX responses identify `nombre` or `idPadre`.

**Tech Stack:** Java 25, Spring MVC/Validation, Thymeleaf, PostgreSQL, JUnit 5, Mockito, Maven.

**Spec:** User-approved category-validation recommendations in the conversation on 2026-11-28; the reported invalid input is shown in the attached category-tree screenshot.

## Global Constraints

- Preserve the existing maximum category-name length of 100 characters.
- Require at least one Unicode letter and reject any run of four or more consecutive decimal digits.
- Accept meaningful names containing digits or punctuation, including `Vitamina B12` and `COVID-19`.
- Trim names and collapse internal whitespace before uniqueness checks and persistence; preserve case-insensitive uniqueness per parent and the database unique index.
- Do not impose a minimum word count or add dependencies.
- Keep existing parent-activity, hierarchy-cycle, and category-deactivation protections.

## Review Focus

- `ddsa232132132123` contains letters, so a numeric-only guard is insufficient; test that the long digit run is rejected as `nombre`.
- `Vitamina B12` and `COVID-19` are valid; test that their shorter digit runs remain accepted.
- Leading, trailing, and repeated whitespace must not create distinct names; test normalization before lookup and save.
- Names without Unicode letters (numeric-only or symbols-only) must be rejected; test accented letters remain valid.
- Invalid, inactive, self, or descendant parents must identify `idPadre`; test service exception fields and HTML/AJAX error mapping.

---

### Task 1: Enforce category-name and parent rules in the service

**Files:**
- Create: `src/main/java/com/farmacia/exception/ValidacionCategoriaException.java`
- Modify: `src/main/java/com/farmacia/service/CategoriaServicio.java`
- Create: `src/test/java/com/farmacia/service/CategoriaServicioValidacionTest.java`

**Interfaces:**
- Produces `ValidacionCategoriaException(String campo, String mensaje)` with `getCampo()`.
- `CategoriaServicio.crear` and `actualizar` continue accepting raw names; they normalize before validating, checking uniqueness, saving, or auditing.
- Invalid name and duplicate-name errors use `campo = "nombre"`; invalid parent and cycle errors use `campo = "idPadre"`.

- [ ] **Step 1: Add failing service tests** for `rechazaNombreConSecuenciaNumericaLarga`, `rechazaNombreSinLetras`, `rechazaNombreQueSuperaCienCaracteres`, `aceptaNombresConNumerosValidos`, `normalizaEspaciosAntesDeComprobarUnicidad`, and `reportaErroresDePadreEnElCampoIdPadre`. Assert that rejected create requests never call `guardar`, normalized names are passed to repository methods, `Vitamina B12` and `COVID-19` are accepted, and parent failures expose the expected field.
- [ ] **Step 2: Run the tests to confirm the missing validation** with `.\mvnw.cmd "-Dtest=CategoriaServicioValidacionTest" test`; the invalid-name and field-mapping cases should fail against the current service.
- [ ] **Step 3: Implement service validation** in `CategoriaServicio`: trim and collapse whitespace, enforce 1–100 characters, require a Unicode letter, reject `\p{Nd}{4,}`, and throw `ValidacionCategoriaException` for invalid names and invalid parent/cycle conditions. Run uniqueness checks and persist/audit the normalized name.
- [ ] **Step 4: Run service tests** with `.\mvnw.cmd "-Dtest=CategoriaServicioValidacionTest,CategoriaServicioTest" test`; expect all tests to pass.
- [ ] **Step 5: Commit the service change** with message `feat: validate category names` and the required Copilot co-author trailer.

### Task 2: Surface validation on category forms and map errors to fields

**Files:**
- Modify: `src/main/java/com/farmacia/controller/CategoriaControlador.java`
- Modify: `src/main/resources/templates/categorias/formulario.html`
- Modify: `src/main/resources/templates/categorias/arbol.html`
- Modify: `src/test/java/com/farmacia/controller/CategoriaControladorTest.java`

**Interfaces:**
- Consumes `ValidacionCategoriaException` from Task 1.
- AJAX failures return `{"errores":{"<campo>":"<mensaje>"}}`; regular form posts add the same error to the corresponding `BindingResult` field.

- [ ] **Step 1: Add failing controller and rendered-form tests** asserting both category-name inputs use `(?=.*\p{L})(?!.*\p{Nd}{4,}).+`, the standalone form permits browser validation, an AJAX parent error returns `$.errores.idPadre`, and an HTML parent error appears on `idPadre`.
- [ ] **Step 2: Run `.\mvnw.cmd "-Dtest=CategoriaControladorTest" test`** and confirm the new assertions fail before implementation.
- [ ] **Step 3: Update both forms** with matching `pattern`, explanatory `title`/help text, and field-level feedback; remove `novalidate` from the standalone form so its native constraints apply.
- [ ] **Step 4: Update controller exception handling** to catch `ValidacionCategoriaException` before `IllegalArgumentException`, add it to the matching `BindingResult` field for HTML, and return its field name in the AJAX error map.
- [ ] **Step 5: Run `.\mvnw.cmd "-Dtest=CategoriaControladorTest" test`** and expect all controller and form assertions to pass.
- [ ] **Step 6: Run final verification** with `.\mvnw.cmd test` and `git diff --check`; expect the complete suite to pass with no whitespace errors.
- [ ] **Step 7: Commit the UI and controller change** with message `feat: show category validation errors` and the required Copilot co-author trailer.
