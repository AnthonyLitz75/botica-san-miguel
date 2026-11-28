# Validacion de observaciones en ordenes de compra Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Exigir una descripcion significativa de al menos 10 palabras al emitir una orden de compra y rechazar observaciones compuestas solamente por numeros.

**Architecture:** Mantener `OrdenCompraFormulario` con su limite de 500 caracteres, agregar la regla semantica de palabras al servicio de dominio antes de persistir, y mostrar una pista y contador accesible junto al textarea. Las pruebas de servicio prueban la regla autoritativa y las pruebas del controlador prueban el error visible y la conservacion del texto.

**Tech Stack:** Java 25, Spring Boot 4.1.2, Jakarta Validation, Thymeleaf, JavaScript vanilla, JUnit 5 y Mockito.

**Spec:** Solicitud directa del usuario para emitir ordenes de compra con observaciones de minimo 10 palabras y sin contenido puramente numerico.

## Global Constraints

- Las observaciones siguen siendo opcionales.
- El limite duro sigue siendo 500 caracteres.
- Las observaciones vacias o compuestas solo por espacios se convierten en `null`.
- Una observacion valida contiene al menos 10 palabras que incluyan letras.
- Una observacion compuesta solo por numeros es invalida, aunque tenga menos de 500 caracteres.
- El servidor es la fuente autoritativa de validacion.

## Review Focus

- Texto de nueve palabras: rechazar con el mismo mensaje de minimo, cubierto en `OrdenCompraServicioTest`.
- Texto de diez palabras: aceptar y persistir normalmente, cubierto en `OrdenCompraServicioTest`.
- Texto solo numerico: rechazar en vez de contarlo como diez palabras, cubierto en `OrdenCompraServicioTest`.
- Espacios vacios o nulos: seguir persistiendo como `null`, cubierto en `OrdenCompraServicioTest`.
- Error del servidor con texto valido en longitud pero insuficiente: conservar el textarea sin borrar el contenido, cubierto en `FormulariosConservanValoresTest`.

---

### Task 1: Probar y implementar la validacion semantica

**Files:**
- Modify: `src/main/java/com/farmacia/service/OrdenCompraServicio.java`
- Modify: `src/test/java/com/farmacia/service/OrdenCompraServicioTest.java`
- Modify: `src/test/java/com/farmacia/controller/FormulariosConservanValoresTest.java`
- Modify: `src/main/resources/templates/ordenes-compra/formulario.html`

**Interfaces:**
- Consumes: `OrdenCompraFormulario.observaciones()`.
- Produces: En [OrdenCompraServicio.java](../../../../../src/main/java/com/farmacia/service/OrdenCompraServicio.java), un metodo privado `validarObservaciones(String observaciones)`.
- Exacta de validacion: contar secuencias de texto que contengan al menos una letra Unicode; exigir 10 secuencias como minimo.
- Mensaje fijo: `Las observaciones deben describir el pedido con al menos 10 palabras`.

- [ ] **Step 1: Agregar pruebas de servicio que fallen**

En `ValidacionCabeceraYObservaciones`, agregar:
- `guardar_observacionesConNuevePalabras_lanzaIllegalArgumentException` usando una cadena de nueve palabras separadas por espacios; esperar el mensaje fijo.
- `guardar_observacionesSoloNumericas_lanzaIllegalArgumentException` usando `"123456789"`; esperar el mismo mensaje.
- `guardar_observacionesConDiezPalabras_persisteNormalmente` usando exactamente diez palabras con letras; configurar usuario, proveedor y medicamento activos y verificar que `ordenRepositorio.guardar` recibe las observaciones sanitizadas.

- [ ] **Step 2: Ejecutar el bloque de pruebas y confirmar el fallo**

Run: `.\mvnw.cmd -Dtest=OrdenCompraServicioTest test -q`

Expected: Falla únicamente por las nuevas pruebas semanticas; las validaciones existentes siguen pasando.

- [ ] **Step 3: Implementar la validacion de palabras**

En `OrdenCompraServicio.guardar`, despues del limite de 500 caracteres y antes de sanitizar a `null`, validar que una observacion no vacia tenga al menos diez palabras.

Definir `MIN_OBSERVACION_PALABRAS = 10`.

Contar palabras como secuencias que contengan al menos una letra Unicode (`\p{L}`), ignorando numeros, espacios y puntuacion suelta. Aplicar el mensaje fijo tanto a texto menor de diez palabras como a texto puramente numerico.

- [ ] **Step 4: Agregar una prueba de controlador para el mensaje visible**

En `FormulariosConservanValoresTest.ordenCompra`, conservar la estructura existente y agregar una prueba nueva:
- Enviar proveedor, medicamento, cantidad valida, costo valido y observacion `"123456789"`.
- Esperar HTTP 200.
- Verificar que el texto permanece en el textarea.
- Verificar que aparece el mensaje `Las observaciones deben describir el pedido con al menos 10 palabras`.

- [ ] **Step 5: Actualizar la interfaz del textarea**

En `formulario.html`, cambiar la etiqueta a indicar el requisito sin hacer que el campo sea obligatorio.

Mantener el campo visualmente opcional, pero mostrar una pista junto al texto:
`Opcional. Si se usa, debe tener al menos 10 palabras y no contener solo numeros.`.

Agregar un contador visible junto al campo que muestre `0 / 10 palabras` y se actualice al escribir. Las palabras del contador deben contar secuencias con al menos una letra Unicode. Marcar el contador con `aria-live="polite"`.

Agregar validacion JavaScript antes del submit para impedir el envio del formulario cuando el contador sea menor de 10, pero no bloquear ni reemplazar la validacion del servidor.

- [ ] **Step 6: Ejecutar las pruebas dirigidas**

Run: `.\mvnw.cmd -Dtest=OrdenCompraServicioTest,FormulariosConservanValoresTest test -q`

Expected: Las pruebas nuevas y existentes pasan con 0 fallos.

- [ ] **Step 7: Ejecutar la suite completa**

Run: `npm run build:css; .\mvnw.cmd test -q`

Expected: CSS generado, 1123 pruebas o mas en verde y 0 fallos.
