/**
 * modulos/modal-confirmar.js — Intercepción accesible de formularios destructivos (#modal-confirmar).
 * Botica San Miguel (AyE)
 */

let formularioPendiente = null;

/**
 * Configura los eventos de confirmación y cancelación sobre #modal-confirmar.
 * @param {Object} opciones
 * @param {(modalId: string, disparador?: HTMLElement|null) => void} opciones.abrirModal
 * @param {() => void} opciones.cerrarModalActivo
 * @returns {{ limpiarPendiente: () => void }}
 */
export function inicializarModalConfirmacion({
  abrirModal,
  cerrarModalActivo,
}) {
  document.addEventListener("click", (e) => {
    if (e.target.closest("#modal-confirmar-accion")) {
      e.preventDefault();
      const formulario = formularioPendiente;
      cerrarModalActivo();
      if (formulario) {
        formulario._confirmado = true;
        if (typeof formulario.requestSubmit === "function") {
          formulario.requestSubmit();
        } else {
          formulario.submit();
        }
      }
      return;
    }

    if (e.target.closest("#modal-confirmar-cancelar")) {
      e.preventDefault();
      cerrarModalActivo();
    }
  });

  document.addEventListener(
    "submit",
    (e) => {
      const formulario = e.target;
      const disparador =
        (e.submitter && typeof e.submitter.closest === "function"
          ? e.submitter.closest("button, [data-confirmar-titulo]")
          : null) ||
        (document.activeElement &&
        typeof document.activeElement.closest === "function"
          ? document.activeElement.closest("button, [data-confirmar-titulo]")
          : null) ||
        e.submitter ||
        document.activeElement;
      const titulo =
        disparador?.getAttribute?.("data-confirmar-titulo") ||
        formulario?.getAttribute?.("data-confirmar-titulo");

      if (!titulo) return;

      if (formulario._confirmado) {
        delete formulario._confirmado;
        return;
      }

      e.preventDefault();

      const modalConfirmar = document.getElementById("modal-confirmar");
      if (!modalConfirmar) {
        formulario._confirmado = true;
        if (typeof formulario.requestSubmit === "function") {
          formulario.requestSubmit();
        } else {
          formulario.submit();
        }
        return;
      }

      const mensaje =
        disparador?.getAttribute?.("data-confirmar-mensaje") ||
        formulario?.getAttribute?.("data-confirmar-mensaje") ||
        "Esta acción no se puede deshacer.";
      const boton =
        disparador?.getAttribute?.("data-confirmar-boton") ||
        formulario?.getAttribute?.("data-confirmar-boton") ||
        "Desactivar";
      const textoCancelar =
        disparador?.getAttribute?.("data-confirmar-cancelar") ||
        formulario?.getAttribute?.("data-confirmar-cancelar") ||
        "Cancelar";

      const elTitulo = modalConfirmar.querySelector("#modal-confirmar-titulo");
      const elMensaje = modalConfirmar.querySelector(
        "#modal-confirmar-mensaje",
      );
      const elBoton = modalConfirmar.querySelector("#modal-confirmar-accion");
      const elCancelar = modalConfirmar.querySelector(
        "#modal-confirmar-cancelar",
      );

      if (elTitulo) elTitulo.textContent = titulo;
      if (elMensaje) elMensaje.textContent = mensaje;
      if (elBoton) elBoton.textContent = boton;
      if (elCancelar) elCancelar.textContent = textoCancelar;

      formularioPendiente = formulario;
      abrirModal("modal-confirmar", disparador);
    },
    true,
  );

  return {
    limpiarPendiente: () => {
      formularioPendiente = null;
    },
  };
}
