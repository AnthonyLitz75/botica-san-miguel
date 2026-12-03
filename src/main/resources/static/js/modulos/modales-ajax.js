/**
 * modulos/modales-ajax.js — Envío AJAX, estado de carga y errores accesibles en modales.
 * Botica San Miguel (AyE)
 */

import { obtenerCsrf } from "../core/api-cliente.js";

const SELECTOR_MODALES_AJAX =
  "#modal-nuevo-cliente, #modal-nuevo-proveedor, #modal-nueva-categoria, #modal-nuevo-usuario, #modal-nuevo-medicamento, [data-ajax-modal]";

/**
 * Limpia marcas y mensajes dinámicos de error dentro de un modal.
 * @param {HTMLElement} modal
 */
export function limpiarErroresModal(modal) {
  modal
    .querySelectorAll(".inp.err")
    .forEach((el) => el.classList.remove("err"));
  modal
    .querySelectorAll('[aria-invalid="true"]')
    .forEach((el) => el.removeAttribute("aria-invalid"));
  modal
    .querySelectorAll('.help.e.error-contacto, [data-error-dinamico="true"]')
    .forEach((el) => el.remove());
}

/**
 * Muestra una alerta general accesible al inicio del cuerpo del modal.
 * @param {HTMLElement} modal
 * @param {string} mensaje
 */
export function mostrarAlertaGeneralModal(modal, mensaje) {
  const cuerpo = modal.querySelector(".mb") || modal.querySelector("form");
  if (!cuerpo) return;

  let alerta = cuerpo.querySelector('[data-alerta-general-modal="true"]');
  if (!alerta) {
    alerta = document.createElement("div");
    alerta.className = "full note aviso-operacion aviso-error";
    alerta.setAttribute("role", "alert");
    alerta.setAttribute("data-error-dinamico", "true");
    alerta.setAttribute("data-alerta-general-modal", "true");
    alerta.style.margin = "0";
    alerta.style.background = "#fff8f9";
    alerta.style.borderColor = "#fecdd3";
    alerta.style.color = "#be123c";
    cuerpo.prepend(alerta);
  }

  alerta.textContent = mensaje;
  alerta.scrollIntoView({ behavior: "smooth", block: "nearest" });
}

/**
 * Muestra errores de validación por campo dentro de un modal y enfoca el primero.
 * @param {HTMLElement} modal
 * @param {Record<string, string>} errores
 * @returns {boolean} true si al menos un error se asignó a un campo existente
 */
export function mostrarErroresModal(modal, errores) {
  let primerInputConError = null;
  let alMenosUnCampo = false;

  for (const [campo, mensaje] of Object.entries(errores)) {
    const input =
      modal.querySelector(`[name="${campo}"]`) ||
      modal.querySelector(`#modal-${campo}`) ||
      modal.querySelector(`#modal-${campo}-prov`) ||
      modal.querySelector(`#modal-existencias-${campo}`);
    if (!input) continue;

    alMenosUnCampo = true;
    if (!primerInputConError) {
      primerInputConError = input;
    }

    const contenedorInp = input.closest(".inp");
    if (contenedorInp) {
      contenedorInp.classList.add("err");
    }

    input.setAttribute("aria-invalid", "true");
    const errorId = `error-${input.id || campo}`;
    input.setAttribute("aria-describedby", errorId);

    const padre =
      (contenedorInp && contenedorInp.parentElement) || input.parentElement;
    let contenedorError = padre.querySelector(`#${errorId}`);
    if (!contenedorError) {
      contenedorError = document.createElement("div");
      contenedorError.id = errorId;
      contenedorError.className = "help e error-contacto";
      contenedorError.setAttribute("role", "alert");
      contenedorError.setAttribute("data-error-dinamico", "true");
      padre.appendChild(contenedorError);
    }
    contenedorError.textContent = mensaje;
    contenedorError.style.display = "block";
  }

  if (primerInputConError) {
    primerInputConError.focus();
  }
  return alMenosUnCampo;
}

/**
 * Registra la intercepción AJAX para formularios dentro de modales de mantenimiento.
 * @param {Object} opciones
 * @param {() => void} opciones.cerrarModalActivo
 */
export function inicializarEnvioModalesAjax({ cerrarModalActivo }) {
  document.addEventListener("submit", async (e) => {
    const formulario = e.target;
    const modal = formulario.closest(SELECTOR_MODALES_AJAX);
    if (!modal || formulario.hasAttribute("data-no-ajax")) return;

    e.preventDefault();
    limpiarErroresModal(modal);

    const url = formulario.action || window.location.href;
    const formData = new FormData(formulario);
    const headers = {
      "X-Requested-With": "XMLHttpRequest",
      Accept: "application/json",
    };

    const csrf = obtenerCsrf();
    if (csrf.token && csrf.headerName) {
      headers[csrf.headerName] = csrf.token;
    }

    const btnSubmit = formulario.querySelector('button[type="submit"]');
    const textoSubmitEl = btnSubmit
      ? btnSubmit.querySelector("span") || btnSubmit
      : null;
    const textoSubmitOriginal = textoSubmitEl ? textoSubmitEl.textContent : "";
    if (btnSubmit) {
      btnSubmit.disabled = true;
      btnSubmit.setAttribute("aria-busy", "true");
      btnSubmit.classList.add("opacity-80", "cursor-wait");
      if (textoSubmitEl) textoSubmitEl.textContent = "Guardando…";
    }

    try {
      const respuesta = await fetch(url, {
        method: "POST",
        headers,
        body: formData,
      });

      if (respuesta.ok) {
        const datos = await respuesta.json().catch(() => ({}));
        cerrarModalActivo();
        if (datos.url && datos.url.includes("?")) {
          window.location.href = datos.url;
        } else if (window.location.search) {
          window.location.reload();
        } else {
          window.location.href =
            datos.url || formulario.action || window.location.href;
        }
        return;
      }

      const datos = await respuesta.json().catch(() => ({}));
      const errores = datos.errores || datos.campos || {};
      let errorMostrado = false;

      if (Object.keys(errores).length > 0) {
        errorMostrado = mostrarErroresModal(modal, errores);
        if (!errorMostrado) {
          const primerMensaje = Object.values(errores).find(
            (v) => typeof v === "string" && v.trim() !== "",
          );
          if (primerMensaje) {
            mostrarAlertaGeneralModal(modal, primerMensaje);
            errorMostrado = true;
          }
        }
      }

      if (!errorMostrado && (datos.mensaje || datos.error)) {
        const mensajeGeneral = datos.mensaje || datos.error;
        const lower = mensajeGeneral.toLowerCase();
        if (
          lower.includes("documento") ||
          lower.includes("ruc") ||
          lower.includes("dni")
        ) {
          errorMostrado = mostrarErroresModal(modal, {
            numeroDocumento: mensajeGeneral,
            ruc: mensajeGeneral,
          });
        } else if (lower.includes("código") || lower.includes("codigo")) {
          errorMostrado = mostrarErroresModal(modal, {
            codigo: mensajeGeneral,
          });
        }
        if (!errorMostrado) {
          mostrarAlertaGeneralModal(modal, mensajeGeneral);
          errorMostrado = true;
        }
      }

      if (!errorMostrado) {
        const mensajeEstado =
          respuesta.status === 401 || respuesta.status === 403
            ? "Tu sesión expiró o no tienes permisos para esta acción. Recarga la página e inicia sesión."
            : "No se pudo completar la operación. Verifica los datos e inténtalo nuevamente.";
        mostrarAlertaGeneralModal(modal, mensajeEstado);
      }
    } catch (err) {
      console.error("Error al procesar formulario modal:", err);
      mostrarAlertaGeneralModal(
        modal,
        "Error de conexión con el servidor. Verifica tu red e inténtalo nuevamente.",
      );
    } finally {
      if (btnSubmit) {
        btnSubmit.disabled = false;
        btnSubmit.removeAttribute("aria-busy");
        btnSubmit.classList.remove("opacity-80", "cursor-wait");
        if (textoSubmitEl && textoSubmitOriginal) {
          textoSubmitEl.textContent = textoSubmitOriginal;
        }
      }
    }
  });
}
