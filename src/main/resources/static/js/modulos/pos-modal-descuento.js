/**
 * pos-modal-descuento.js — Modal de Descuentos para Caja POS
 * Botica San Miguel (AyE)
 */

import { formatearMoneda } from "../core/api-cliente.js";
import { manejarFocusTrap, notificarCambioModal } from "../core/focus-trap.js";
import {
  calcularVistaPreviaDescuento,
  convertirValorDescuento,
} from "./pos-calculo-descuento.js";

let contextoActual = null;
let modoActivo = "monto";
let ultimoDisparadorDescuento = null;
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
    presets: document.getElementById("modal-desc-presets"),
    cajaPrevia: document.getElementById("caja-previa-descuento"),
    textoPreviaDesc: document.getElementById("texto-previa-descuento"),
    textoPreviaTotal: document.getElementById("texto-previa-nuevo-total"),
    mensajeError: document.getElementById("mensaje-error-descuento"),
    btnQuitar: document.getElementById("btn-quitar-descuento"),
    btnCancelar: document.getElementById("btn-cancelar-descuento"),
    btnAplicar: document.getElementById("btn-aplicar-descuento"),
    nombreMedicamento: document.getElementById("modal-descuento-producto-nombre"),
    subtotalLinea: document.getElementById("modal-descuento-subtotal-linea"),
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
  if (els.presets) els.presets.classList.toggle("hidden", esMonto);
}

function cambiarModo(nuevoModo, enfocarTab = false) {
  if (modoActivo === nuevoModo) return;
  const els = obtenerElementos();
  if (!els.backdrop) return;

  const subtotal = contextoActual ? contextoActual.subtotal : 0;
  modoActivo = nuevoModo;
  aplicarEstadoTabs(els, nuevoModo);
  els.inputValor.value = convertirValorDescuento(subtotal, els.inputValor.value, nuevoModo);
  recalcularVistaPrevia();

  if (enfocarTab) {
    (nuevoModo === "monto" ? els.tabMonto : els.tabPorcentaje)?.focus();
  } else {
    els.inputValor.focus();
    els.inputValor.select();
  }
}

function recalcularVistaPrevia() {
  const els = obtenerElementos();
  if (!els.backdrop || !contextoActual) {
    return { esValido: false, descuentoFinalSoles: 0 };
  }

  const { esValido, descuentoFinalSoles, nuevoTotal, mensaje } =
    calcularVistaPreviaDescuento(contextoActual.subtotal, els.inputValor.value, modoActivo);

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
  if (els.cajaPrevia) els.cajaPrevia.classList.toggle("caja-previa-error", !esValido);
  if (els.btnAplicar) els.btnAplicar.disabled = !esValido;

  return { esValido, descuentoFinalSoles };
}

function ejecutarDescuento(montoFormateado) {
  if (!contextoActual) return;
  const callback = contextoActual.onAplicar;
  cerrarModalDescuento();
  if (typeof callback === "function") callback(montoFormateado);
}

function confirmarYAplicar() {
  const { esValido, descuentoFinalSoles } = recalcularVistaPrevia();
  if (esValido) ejecutarDescuento(descuentoFinalSoles.toFixed(2));
}

export function abrirModalDescuento(opciones) {
  const els = obtenerElementos();
  if (!els.backdrop) return;

  ultimoDisparadorDescuento = document.activeElement;
  const nombreTexto =
    typeof opciones?.nombre === "string" && opciones.nombre.trim().length > 0
      ? opciones.nombre.trim()
      : "este medicamento";

  contextoActual = {
    idMedicamento: opciones?.idMedicamento ?? null,
    nombre: nombreTexto,
    subtotal: Number(opciones?.subtotal) || 0,
    precioUnitario: Number(opciones?.precioUnitario) || 0,
    cantidad: Number(opciones?.cantidad) || 1,
    descuentoActual: Number(opciones?.descuentoActual) || 0,
    onAplicar: opciones?.onAplicar ?? null,
  };

  modoActivo = "monto";
  aplicarEstadoTabs(els, "monto");
  els.inputValor.value = contextoActual.descuentoActual.toFixed(2);

  if (els.nombreMedicamento) els.nombreMedicamento.textContent = contextoActual.nombre;
  if (els.subtotalLinea) {
    els.subtotalLinea.textContent = `· Máx. ${formatearMoneda(contextoActual.subtotal)}`;
  }
  if (els.btnQuitar) {
    els.btnQuitar.classList.toggle("hidden", contextoActual.descuentoActual <= 0);
  }

  recalcularVistaPrevia();
  els.backdrop.classList.remove("hidden");
  els.backdrop.style.display = "flex";
  document.body.classList.add("modal-abierto");
  notificarCambioModal();

  setTimeout(() => {
    els.inputValor.focus();
    els.inputValor.select();
  }, 50);
}

export function cerrarModalDescuento() {
  const els = obtenerElementos();
  if (!els.backdrop) return;

  els.backdrop.classList.add("hidden");
  els.backdrop.style.display = "none";
  document.body.classList.remove("modal-abierto");
  notificarCambioModal();
  if (els.nombreMedicamento) els.nombreMedicamento.textContent = "este medicamento";
  if (els.subtotalLinea) els.subtotalLinea.textContent = "";
  contextoActual = null;
  if (ultimoDisparadorDescuento && typeof ultimoDisparadorDescuento.focus === "function" && document.contains(ultimoDisparadorDescuento)) {
    const target = ultimoDisparadorDescuento;
    requestAnimationFrame(() => target.focus());
  }
  ultimoDisparadorDescuento = null;
}

export function inicializarModalDescuento() {
  const els = obtenerElementos();
  if (!els.backdrop) return;

  const manejarTeclaTab = (e) => {
    if (e.key === "ArrowRight" || e.key === "End") {
      e.preventDefault();
      cambiarModo("porcentaje", true);
    } else if (e.key === "ArrowLeft" || e.key === "Home") {
      e.preventDefault();
      cambiarModo("monto", true);
    }
  };

  if (els.tabMonto) {
    els.tabMonto.addEventListener("click", () => cambiarModo("monto"));
    els.tabMonto.addEventListener("keydown", manejarTeclaTab);
  }
  if (els.tabPorcentaje) {
    els.tabPorcentaje.addEventListener("click", () => cambiarModo("porcentaje"));
    els.tabPorcentaje.addEventListener("keydown", manejarTeclaTab);
  }
  if (els.presets) {
    els.presets.addEventListener("click", (e) => {
      const btn = e.target.closest("[data-pct]");
      if (!btn || !els.inputValor) return;
      els.inputValor.value = btn.dataset.pct;
      recalcularVistaPrevia();
      els.inputValor.focus();
    });
  }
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

  els.btnQuitar?.addEventListener("click", () => ejecutarDescuento("0.00"));
  els.btnAplicar?.addEventListener("click", confirmarYAplicar);
  els.btnCancelar?.addEventListener("click", cerrarModalDescuento);
  els.btnCerrar?.addEventListener("click", cerrarModalDescuento);

  els.backdrop.addEventListener("click", (e) => {
    if (e.target === els.backdrop) cerrarModalDescuento();
  });

  document.addEventListener("keydown", (e) => {
    if (els.backdrop.classList.contains("hidden") || els.backdrop.style.display === "none") return;
    if (e.key === "Escape") {
      cerrarModalDescuento();
      return;
    }
    manejarFocusTrap(e, els.dialogo || els.backdrop);
  });
}
