/**
 * pos-modal-descuento.js — Componente Modal Flotante de Descuentos para Caja POS
 * Botica San Miguel (AyE)
 *
 * Permite aplicar descuentos por Monto fijo (S/) o por Porcentaje (%) a una
 * línea seleccionada de la canasta, con vista previa reactiva en tiempo real,
 * validación estricta de límites (no negativo, no superior al subtotal) y
 * control accesible (Escape, Enter, trampeo de foco).
 */

import { formatearMoneda } from "../core/api-cliente.js";
import { manejarFocusTrap, notificarCambioModal } from "../core/focus-trap.js";
import { calcularVistaPreviaDescuento } from "./pos-calculo-descuento.js";

// Estado interno del modal
let contextoActual = null;
let modoActivo = "monto"; // 'monto' | 'porcentaje'
let ultimoDisparadorDescuento = null;

/**
 * Elementos del DOM cacheados para máxima eficiencia
 */
let dom = null;

function obtenerElementos() {
  if (dom) return dom;
  dom = {
    backdrop: document.getElementById("modal-descuento-backdrop"),
    dialogo: document.getElementById("modal-descuento-dialogo"),
    btnCerrar: document.getElementById("modal-descuento-cerrar"),
    tabMonto: document.getElementById("tab-descuento-monto"),
    tabPorcentaje: document.getElementById("tab-descuento-porcentaje"),
    labelInput: document.getElementById("label-input-descuento"),
    inputValor: document.getElementById("input-valor-descuento"),
    indicadorUnidad: document.getElementById("indicador-unidad-descuento"),
    cajaPrevia: document.getElementById("caja-previa-descuento"),
    textoPreviaDesc: document.getElementById("texto-previa-descuento"),
    textoPreviaTotal: document.getElementById("texto-previa-nuevo-total"),
    mensajeError: document.getElementById("mensaje-error-descuento"),
    btnCancelar: document.getElementById("btn-cancelar-descuento"),
    btnAplicar: document.getElementById("btn-aplicar-descuento"),
    nombreMedicamento: document.getElementById(
      "modal-descuento-producto-nombre",
    ),
  };
  return dom;
}

function aplicarEstadoTabs(els, modo) {
  const esMonto = modo === "monto";
  els.tabMonto.classList.toggle("tab-activa", esMonto);
  els.tabMonto.classList.toggle("tab-inactiva", !esMonto);
  els.tabMonto.setAttribute("aria-selected", esMonto ? "true" : "false");
  els.tabPorcentaje.classList.toggle("tab-activa", !esMonto);
  els.tabPorcentaje.classList.toggle("tab-inactiva", esMonto);
  els.tabPorcentaje.setAttribute("aria-selected", esMonto ? "false" : "true");
  els.labelInput.textContent = esMonto
    ? "Monto del descuento (S/)"
    : "Porcentaje de descuento (%)";
  els.indicadorUnidad.textContent = esMonto ? "S/" : "%";
  els.inputValor.placeholder = esMonto ? "0.00" : "0";
}

function cambiarModo(nuevoModo) {
  if (modoActivo === nuevoModo) return;
  const els = obtenerElementos();
  if (!els.backdrop) return;

  const valorActual =
    Number.parseFloat(String(els.inputValor.value || "").replace(",", ".")) ||
    0;
  const subtotal = contextoActual ? contextoActual.subtotal : 0;
  modoActivo = nuevoModo;
  aplicarEstadoTabs(els, nuevoModo);

  if (nuevoModo === "monto") {
    els.inputValor.value = Math.min(
      subtotal,
      subtotal * (valorActual / 100),
    ).toFixed(2);
  } else {
    const pct =
      subtotal > 0
        ? Math.min(100, Math.max(0, (valorActual / subtotal) * 100))
        : 0;
    els.inputValor.value = Number.isInteger(pct) ? String(pct) : pct.toFixed(2);
  }

  recalcularVistaPrevia();
  els.inputValor.focus();
  els.inputValor.select();
}

/**
 * Calcula el descuento en soles y el nuevo total con base en la entrada actual.
 * Actualiza la vista previa y valida límites de negocio.
 * @returns {{ esValido: boolean, descuentoFinalSoles: number }}
 */
function recalcularVistaPrevia() {
  const els = obtenerElementos();
  if (!els.backdrop || !contextoActual) {
    return { esValido: false, descuentoFinalSoles: 0 };
  }

  const { esValido, descuentoFinalSoles, nuevoTotal, mensaje } =
    calcularVistaPreviaDescuento(
      contextoActual.subtotal,
      els.inputValor.value,
      modoActivo,
    );

  if (els.textoPreviaDesc) {
    els.textoPreviaDesc.textContent = `Se aplicará un descuento de ${formatearMoneda(descuentoFinalSoles)}`;
  }
  if (els.textoPreviaTotal) {
    els.textoPreviaTotal.textContent = `Nuevo total: ${formatearMoneda(nuevoTotal)}`;
  }

  if (els.mensajeError) {
    els.mensajeError.textContent = esValido ? "" : mensaje;
    els.mensajeError.classList.toggle("hidden", esValido);
    els.mensajeError.style.display = esValido ? "none" : "block";
  }

  if (els.cajaPrevia) {
    els.cajaPrevia.classList.toggle("caja-previa-error", !esValido);
  }

  if (els.btnAplicar) {
    els.btnAplicar.disabled = !esValido;
  }

  return { esValido, descuentoFinalSoles };
}

/**
 * Aplica el descuento confirmado y ejecuta la acción hacia el orquestador.
 */
function confirmarYAplicar() {
  const { esValido, descuentoFinalSoles } = recalcularVistaPrevia();
  if (!esValido || !contextoActual) return;

  const callback = contextoActual.onAplicar;
  cerrarModalDescuento();

  if (typeof callback === "function") {
    callback(descuentoFinalSoles.toFixed(2));
  }
}

/**
 * Abre el modal de descuentos con la configuración de la línea seleccionada.
 * @param {Object} opciones
 * @param {number|string} opciones.idMedicamento
 * @param {string} opciones.nombre
 * @param {number} opciones.subtotal
 * @param {number} [opciones.precioUnitario=0]
 * @param {number} [opciones.cantidad=1]
 * @param {number} [opciones.descuentoActual=0]
 * @param {(descuentoFinal: string) => void} opciones.onAplicar
 */
export function abrirModalDescuento(opciones) {
  const els = obtenerElementos();
  if (!els.backdrop) return;

  ultimoDisparadorDescuento = document.activeElement;

  const nombreTexto =
    opciones &&
    opciones.nombre &&
    typeof opciones.nombre === "string" &&
    opciones.nombre.trim().length > 0
      ? opciones.nombre.trim()
      : "este medicamento";

  contextoActual = {
    idMedicamento: opciones ? opciones.idMedicamento : null,
    nombre: nombreTexto,
    subtotal: Number(opciones ? opciones.subtotal : 0) || 0,
    precioUnitario: Number(opciones ? opciones.precioUnitario : 0) || 0,
    cantidad: Number(opciones ? opciones.cantidad : 1) || 1,
    descuentoActual: Number(opciones ? opciones.descuentoActual : 0) || 0,
    onAplicar: opciones ? opciones.onAplicar : null,
  };

  modoActivo = "monto";
  aplicarEstadoTabs(els, "monto");
  els.inputValor.value = contextoActual.descuentoActual.toFixed(2);

  if (els.nombreMedicamento) {
    els.nombreMedicamento.textContent = contextoActual.nombre;
  }

  recalcularVistaPrevia();

  // Mostrar modal accesible
  els.backdrop.classList.remove("hidden");
  els.backdrop.style.display = "flex";
  document.body.classList.add("modal-abierto");
  notificarCambioModal();

  // Foco automático en el input
  setTimeout(() => {
    els.inputValor.focus();
    els.inputValor.select();
  }, 50);
}

/**
 * Cierra la ventana modal sin aplicar cambios.
 */
export function cerrarModalDescuento() {
  const els = obtenerElementos();
  if (!els.backdrop) return;

  els.backdrop.classList.add("hidden");
  els.backdrop.style.display = "none";
  document.body.classList.remove("modal-abierto");
  notificarCambioModal();
  if (els.nombreMedicamento) {
    els.nombreMedicamento.textContent = "este medicamento";
  }
  contextoActual = null;
  if (
    ultimoDisparadorDescuento &&
    typeof ultimoDisparadorDescuento.focus === "function" &&
    document.contains(ultimoDisparadorDescuento)
  ) {
    const target = ultimoDisparadorDescuento;
    requestAnimationFrame(() => target.focus());
  }
  ultimoDisparadorDescuento = null;
}

/**
 * Inicializa los escuchadores de eventos del modal de descuento.
 */
export function inicializarModalDescuento() {
  const els = obtenerElementos();
  if (!els.backdrop) return;

  // Clic en pestaña Monto
  if (els.tabMonto) {
    els.tabMonto.addEventListener("click", () => cambiarModo("monto"));
  }

  // Clic en pestaña Porcentaje
  if (els.tabPorcentaje) {
    els.tabPorcentaje.addEventListener("click", () =>
      cambiarModo("porcentaje"),
    );
  }

  // Entrada reactiva en el input
  if (els.inputValor) {
    els.inputValor.addEventListener("input", recalcularVistaPrevia);
    els.inputValor.addEventListener("keydown", (e) => {
      if (e.isComposing || e.keyCode === 229) return;
      if (e.key === "Enter") {
        e.preventDefault();
        confirmarYAplicar();
      } else if (e.key === "Escape") {
        e.preventDefault();
        cerrarModalDescuento();
      }
    });
  }

  // Botón Aplicar
  if (els.btnAplicar) {
    els.btnAplicar.addEventListener("click", confirmarYAplicar);
  }

  // Botón Cancelar y Botón X
  if (els.btnCancelar) {
    els.btnCancelar.addEventListener("click", cerrarModalDescuento);
  }
  if (els.btnCerrar) {
    els.btnCerrar.addEventListener("click", cerrarModalDescuento);
  }

  // Clic en el backdrop exterior para cerrar
  els.backdrop.addEventListener("click", (e) => {
    if (e.target === els.backdrop) {
      cerrarModalDescuento();
    }
  });

  // Tecla Escape y Focus Trap (Tab / Shift+Tab) cuando el modal está abierto
  document.addEventListener("keydown", (e) => {
    if (
      els.backdrop.classList.contains("hidden") ||
      els.backdrop.style.display === "none"
    )
      return;

    if (e.key === "Escape") {
      cerrarModalDescuento();
      return;
    }

    manejarFocusTrap(e, els.dialogo || els.backdrop);
  });
}
