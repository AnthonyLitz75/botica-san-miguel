/**
 * modales.js — Orquestador de Diálogos Modales Accesibles (ES Module).
 * Botica San Miguel (AyE)
 */

import { aplicarEstadoVisualDocumento } from "./core/validador-docs.js";
import { validarTelefonoPeruano } from "./core/validador-contactos.js";
import { manejarFocusTrap, notificarCambioModal } from "./core/focus-trap.js";
import { inicializarModalConfirmacion } from "./modulos/modal-confirmar.js";
import { inicializarEnvioModalesAjax } from "./modulos/modales-ajax.js";
import { configurarFormularioModal } from "./modulos/modal-relleno.js";

let modalActivo = null;
let ultimoElementoFoco = null;
let limpiarConfirmacion = () => {};

function enfocarConReintento(el, maxIntentos = 10) {
  if (!el) return;
  let intentos = 0;
  function intentar() {
    el.focus();
    if (document.activeElement === el || intentos >= maxIntentos) return;
    intentos++;
    requestAnimationFrame(intentar);
  }
  requestAnimationFrame(intentar);
}

/**
 * Abre un modal por su ID, gestionando foco y estado accesible.
 * @param {string} modalId
 * @param {HTMLElement|null} disparador
 */
export function abrirModal(modalId, disparador = null) {
  const modal = document.getElementById(modalId);
  if (!modal) return;

  ultimoElementoFoco =
    (disparador && typeof disparador.closest === "function"
      ? disparador.closest("button, a, input, select")
      : null) ||
    disparador ||
    document.activeElement;
  modalActivo = modal;

  configurarFormularioModal(modal, disparador);

  modal.classList.add("activo");
  modal.setAttribute("aria-hidden", "false");
  document.body.style.overflow = "hidden";
  notificarCambioModal();

  if (modalId === "modal-confirmar") {
    const btnCancelar = modal.querySelector("#modal-confirmar-cancelar");
    if (btnCancelar) {
      enfocarConReintento(btnCancelar);
      return;
    }
  }

  const primerControl = modal.querySelector(
    'input:not([type="hidden"]):not([readonly]), select, textarea, button:not(.btn-cerrar-modal)',
  );
  if (primerControl) {
    enfocarConReintento(primerControl);
  }
}

/**
 * Cierra el modal activo y devuelve el foco al disparador original.
 */
export function cerrarModalActivo() {
  if (!modalActivo) return;

  modalActivo.classList.remove("activo");
  modalActivo.setAttribute("aria-hidden", "true");
  document.body.style.overflow = "";
  limpiarConfirmacion();

  const elementoADevolver = ultimoElementoFoco;
  modalActivo = null;
  notificarCambioModal();

  if (elementoADevolver && typeof elementoADevolver.focus === "function") {
    requestAnimationFrame(() => {
      try {
        elementoADevolver.focus();
      } catch (_err) {
        // Ignorar si el elemento dejó de estar conectado
      }
    });
  }
}

function inicializarEventosModales() {
  const confirmacion = inicializarModalConfirmacion({ abrirModal, cerrarModalActivo });
  limpiarConfirmacion = confirmacion.limpiarPendiente;
  inicializarEnvioModalesAjax({ cerrarModalActivo });

  document.addEventListener("click", (e) => {
    const disparador = e.target.closest("[data-modal-open]");
    if (disparador) {
      const modalId = disparador.getAttribute("data-modal-open");
      if (document.getElementById(modalId)) {
        e.preventDefault();
        abrirModal(modalId, disparador);
        return;
      }
    }

    if (e.target.closest(".btn-cerrar-modal") || e.target.closest("[data-modal-close]")) {
      e.preventDefault();
      cerrarModalActivo();
      return;
    }

    if (modalActivo && e.target === modalActivo) {
      cerrarModalActivo();
      return;
    }

    const btnDoc = e.target.closest(".btn-toggle-doc");
    if (btnDoc) {
      const tipo = btnDoc.getAttribute("data-tipo");
      const modal = btnDoc.closest(".md");
      if (!modal) return;

      modal.querySelectorAll(".btn-toggle-doc").forEach((b) => {
        b.classList.remove("on");
        b.setAttribute("aria-pressed", "false");
      });
      btnDoc.classList.add("on");
      btnDoc.setAttribute("aria-pressed", "true");

      const inputTipo = modal.querySelector("#modal-tipoDocumento");
      if (inputTipo) inputTipo.value = tipo;

      const inputNum = modal.querySelector("#modal-numeroDocumento");
      if (!inputNum) return;
      const contenedorHelp = modal.querySelector("#help-modal-doc");

      if (tipo === "DNI") {
        inputNum.setAttribute("maxlength", "8");
        inputNum.setAttribute("data-valida", "dni");
        inputNum.setAttribute("placeholder", "8 dígitos para DNI");
        if (contenedorHelp) contenedorHelp.textContent = "8 dígitos numéricos";
      } else {
        inputNum.setAttribute("maxlength", "11");
        inputNum.setAttribute("data-valida", "ruc");
        inputNum.setAttribute("placeholder", "11 dígitos para RUC");
        if (contenedorHelp) contenedorHelp.textContent = "11 dígitos (RUC)";
      }
      inputNum.dispatchEvent(new Event("input", { bubbles: true }));
    }
  });

  document.addEventListener("keydown", (e) => {
    if (!modalActivo) return;
    if (e.key === "Escape") {
      e.preventDefault();
      cerrarModalActivo();
      return;
    }
    manejarFocusTrap(e, modalActivo);
  });

  document.addEventListener("input", (e) => {
    const input = e.target;
    if (input.id === "modal-telefono" || input.id === "modal-telefono-prov") {
      const resultado = validarTelefonoPeruano(input.value);
      input.setCustomValidity(resultado.mensaje);
    } else if (input.matches('[data-valida="ruc"]')) {
      const contenedorHelp = input
        .closest(".mb, form")
        ?.querySelector(`[data-help-for="${input.id}"]`);
      aplicarEstadoVisualDocumento(input, contenedorHelp, "RUC");
    } else if (input.matches('[data-valida="dni"]')) {
      const contenedorHelp = input
        .closest(".mb, form")
        ?.querySelector(`[data-help-for="${input.id}"]`);
      aplicarEstadoVisualDocumento(input, contenedorHelp, "DNI");
    }
  });
}

if (typeof window !== "undefined") {
  window.BoticaModales = { abrir: abrirModal, cerrar: cerrarModalActivo };
}

if (typeof document !== "undefined") {
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", inicializarEventosModales);
  } else {
    inicializarEventosModales();
  }
}
