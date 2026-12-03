/**
 * Lógica interactiva multi-ítem del formulario de orden de compra (cumplimiento CSP).
 */
document.addEventListener("DOMContentLoaded", () => {
  const selectProveedor = document.getElementById("idProveedor");
  const listaDetalles = document.getElementById("lista-detalles-orden");
  const btnAgregarFila = document.getElementById("btn-agregar-fila-orden");
  const plantillaFila = document.getElementById("plantilla-fila-orden");
  const importePrevio = document.getElementById("importe-previo");
  const resumenProveedor = document.getElementById("resumen-proveedor");
  const resumenMedicamento = document.getElementById("resumen-medicamento");
  const resumenCalculo = document.getElementById("resumen-calculo");
  const observaciones = document.getElementById("observaciones");
  const contadorObservaciones = document.getElementById(
    "observaciones-contador",
  );

  function contarPalabrasConLetras(texto) {
    const tokens = texto.match(/[\p{L}\p{M}\p{N}]+/gu);
    if (!tokens) return 0;
    let cantidad = 0;
    for (const token of tokens) {
      if (/\p{L}/u.test(token)) cantidad++;
    }
    return cantidad;
  }

  function actualizarContadorObservaciones() {
    if (observaciones && contadorObservaciones) {
      contadorObservaciones.textContent = `${contarPalabrasConLetras(observaciones.value)} / 10 palabras`;
      observaciones.setCustomValidity("");
    }
  }

  function reindexarFilas() {
    if (!listaDetalles) return;
    const filas = Array.from(
      listaDetalles.querySelectorAll(".fila-detalle-orden"),
    );
    const unica = filas.length <= 1;

    filas.forEach((fila, indice) => {
      fila.dataset.indice = String(indice);
      const etiqueta = fila.querySelector(".fila-numero-etiqueta");
      if (etiqueta) etiqueta.textContent = `Línea #${indice + 1}`;

      const btnQuitar = fila.querySelector(".btn-quitar-fila-orden");
      if (btnQuitar) btnQuitar.classList.toggle("hidden", unica);

      const idMed = indice === 0 ? "medicamento" : `medicamento-${indice}`;
      const idCant = indice === 0 ? "cantidad" : `cantidad-${indice}`;
      const idCosto = indice === 0 ? "costo" : `costo-${indice}`;

      const selMed = fila.querySelector(".campo-orden-medicamento");
      const inpCant = fila.querySelector(".campo-orden-cantidad");
      const inpCosto = fila.querySelector(".campo-orden-costo");
      const lblMed = fila.querySelector(
        ".lbl-orden-medicamento, label[for^='medicamento']",
      );
      const lblCant = fila.querySelector(
        ".lbl-orden-cantidad, label[for^='cantidad']",
      );
      const lblCosto = fila.querySelector(
        ".lbl-orden-costo, label[for^='costo']",
      );

      if (selMed) {
        selMed.id = idMed;
        selMed.name = `detalles[${indice}].idMedicamento`;
      }
      if (lblMed) lblMed.setAttribute("for", idMed);

      if (inpCant) {
        inpCant.id = idCant;
        inpCant.name = `detalles[${indice}].cantidadSolicitada`;
      }
      if (lblCant) lblCant.setAttribute("for", idCant);

      if (inpCosto) {
        inpCosto.id = idCosto;
        inpCosto.name = `detalles[${indice}].costoUnitario`;
      }
      if (lblCosto) lblCosto.setAttribute("for", idCosto);
    });
  }

  function validarMedicamentosUnicos() {
    if (!listaDetalles) return true;
    const selects = Array.from(
      listaDetalles.querySelectorAll(".campo-orden-medicamento"),
    );
    const vistos = new Set();
    let sinDuplicados = true;

    selects.forEach((sel) => {
      sel.setCustomValidity("");
      if (sel.value) {
        if (vistos.has(sel.value)) {
          sel.setCustomValidity(
            "No puedes repetir el mismo medicamento en la orden.",
          );
          sinDuplicados = false;
        } else {
          vistos.add(sel.value);
        }
      }
    });
    return sinDuplicados;
  }

  function actualizarResumenOrden() {
    validarMedicamentosUnicos();
    const filas = listaDetalles
      ? Array.from(listaDetalles.querySelectorAll(".fila-detalle-orden"))
      : [];
    let totalAcumulado = 0;
    let totalUnidades = 0;
    const nombresSeleccionados = [];
    let detalleUnico = "—";

    filas.forEach((fila) => {
      const selMed = fila.querySelector(".campo-orden-medicamento");
      const inpCant = fila.querySelector(".campo-orden-cantidad");
      const inpCosto = fila.querySelector(".campo-orden-costo");
      const cant = Number.parseFloat(inpCant?.value) || 0;
      const costo = Number.parseFloat(inpCosto?.value) || 0;

      if (selMed && selMed.value) {
        const opt = selMed.options[selMed.selectedIndex];
        if (opt) nombresSeleccionados.push(opt.text);
      }
      if (cant > 0 && costo >= 0) {
        totalAcumulado += cant * costo;
        totalUnidades += cant;
        if (filas.length === 1) {
          detalleUnico = `${cant} × S/ ${costo.toFixed(2)}`;
        }
      }
    });

    if (importePrevio)
      importePrevio.textContent = `S/ ${totalAcumulado.toFixed(2)}`;

    if (resumenProveedor && selectProveedor) {
      const optProv = selectProveedor.options[selectProveedor.selectedIndex];
      resumenProveedor.textContent =
        optProv && optProv.value ? optProv.text : "— Sin seleccionar —";
    }

    if (resumenMedicamento) {
      if (nombresSeleccionados.length === 0) {
        resumenMedicamento.textContent = "— Sin seleccionar —";
      } else if (nombresSeleccionados.length === 1) {
        resumenMedicamento.textContent = nombresSeleccionados[0];
      } else {
        resumenMedicamento.textContent = `${nombresSeleccionados.length} medicamentos (${nombresSeleccionados[0]} + ${nombresSeleccionados.length - 1} más)`;
      }
    }

    if (resumenCalculo) {
      resumenCalculo.textContent =
        filas.length <= 1
          ? detalleUnico
          : `${filas.length} líneas · ${totalUnidades} unidades totales`;
    }
  }

  if (observaciones) {
    observaciones.addEventListener("input", actualizarContadorObservaciones);
    observaciones.form?.addEventListener("submit", (evento) => {
      reindexarFilas();
      if (!validarMedicamentosUnicos()) {
        evento.preventDefault();
        listaDetalles
          ?.querySelector(".campo-orden-medicamento:invalid")
          ?.reportValidity();
        return;
      }
      const cantidadPalabras = contarPalabrasConLetras(observaciones.value);
      if (observaciones.value.trim() && cantidadPalabras < 10) {
        evento.preventDefault();
        observaciones.setCustomValidity(
          "Las observaciones deben describir el pedido con al menos 10 palabras",
        );
        observaciones.reportValidity();
      }
    });
    actualizarContadorObservaciones();
  }

  if (btnAgregarFila && plantillaFila && listaDetalles) {
    btnAgregarFila.addEventListener("click", () => {
      const baseSelect = document.getElementById("medicamento");
      const fragment = plantillaFila.content.cloneNode(true);
      const nuevaFila = fragment.querySelector(".fila-detalle-orden");
      const nuevoSelect = nuevaFila?.querySelector(".campo-orden-medicamento");
      if (baseSelect && nuevoSelect) {
        Array.from(baseSelect.options).forEach((opt) => {
          const copia = opt.cloneNode(true);
          copia.selected = false;
          nuevoSelect.appendChild(copia);
        });
      }
      listaDetalles.appendChild(fragment);
      reindexarFilas();
      actualizarResumenOrden();
      nuevoSelect?.focus();
    });
  }

  if (listaDetalles) {
    listaDetalles.addEventListener("click", (e) => {
      const btnQuitar = e.target.closest(".btn-quitar-fila-orden");
      if (!btnQuitar) return;
      const filas = listaDetalles.querySelectorAll(".fila-detalle-orden");
      if (filas.length <= 1) return;
      btnQuitar.closest(".fila-detalle-orden")?.remove();
      reindexarFilas();
      actualizarResumenOrden();
    });

    listaDetalles.addEventListener("change", (e) => {
      if (e.target.matches(".campo-orden-medicamento")) {
        actualizarResumenOrden();
      }
    });

    listaDetalles.addEventListener("input", (e) => {
      if (e.target.matches(".campo-orden-cantidad, .campo-orden-costo")) {
        actualizarResumenOrden();
      }
    });
  }

  selectProveedor?.addEventListener("change", actualizarResumenOrden);
  reindexarFilas();
  actualizarResumenOrden();
});
