/**
 * modulos/pos-atajos.js — Atajos ergonómicos de teclado (F2, F4, F9, Ctrl+Z), selector de pago y cancelación
 * Botica San Miguel (AyE)
 * Optimizado para velocidad de mostrador de farmacia.
 */

import {
  esElementoEnfocable,
  manejarFocusTrap,
  notificarCambioModal,
} from "../core/focus-trap.js";

function hayDialogoAbierto() {
  return (
    document.body.classList.contains("modal-abierto") ||
    document.body.classList.contains("sidebar-abierto") ||
    Boolean(
      document.querySelector(
        ".modal-descuento-backdrop:not(.hidden), .modal-cancelar-backdrop:not(.hidden), .ov.on",
      ),
    )
  );
}

/**
 * Configura los atajos globales de teclado para el mostrador:
 * - F2: Enfocar buscador de medicamentos
 * - F4: Enfocar buscador de clientes
 * - F9: Cobrar y confirmar venta
 * @param {Object} opciones
 * @param {function(): void} opciones.onConfirmar
 * @param {function(): void} [opciones.onDeshacer]
 */
export function configurarAtajosTeclado({ onConfirmar, onDeshacer }) {
  document.addEventListener("keydown", (e) => {
    if (hayDialogoAbierto()) return;

    if (e.key === "F2") {
      e.preventDefault();
      const inputBuscar = document.getElementById("buscar-caja");
      if (inputBuscar) {
        inputBuscar.focus();
        inputBuscar.select();
      }
    } else if (e.key === "F4") {
      e.preventDefault();
      const inputCli = document.getElementById("cliente-caja");
      if (inputCli) {
        inputCli.focus();
        inputCli.select();
      }
    } else if (e.key === "F9") {
      if (e.repeat) return;
      e.preventDefault();
      const btnConfirmar = document.getElementById("boton-confirmar");
      if (
        btnConfirmar &&
        !btnConfirmar.disabled &&
        typeof onConfirmar === "function"
      ) {
        void onConfirmar();
      }
    } else if (
      (e.ctrlKey || e.metaKey) &&
      !e.shiftKey &&
      !e.altKey &&
      e.key.toLowerCase() === "z"
    ) {
      const activo = document.activeElement;
      const enCampoTexto =
        activo &&
        (activo.tagName === "INPUT" ||
          activo.tagName === "TEXTAREA" ||
          activo.isContentEditable);
      if (enCampoTexto) return;
      const btnDeshacer = document.getElementById("boton-deshacer");
      if (
        btnDeshacer &&
        !btnDeshacer.disabled &&
        typeof onDeshacer === "function"
      ) {
        e.preventDefault();
        void onDeshacer();
      }
    }
  });
}

/**
 * Configura el selector visual segmentado de método de pago (.seg).
 * @param {{onCambioPago?: function(string): void}} [opciones]
 */
export function configurarSelectorPago({ onCambioPago } = {}) {
  const selectorPago = document.getElementById("selector-pago");
  if (!selectorPago) return;

  const seleccionar = (opcion) => {
    if (opcion) {
      selectorPago.querySelectorAll("[data-metodo]").forEach((el) => {
        el.classList.remove("on");
        el.setAttribute("aria-pressed", "false");
      });
      opcion.classList.add("on");
      opcion.setAttribute("aria-pressed", "true");
      if (typeof onCambioPago === "function") {
        onCambioPago(opcion.dataset.metodo || "EFECTIVO");
      }
    }
  };

  selectorPago.addEventListener("click", (e) => {
    seleccionar(e.target.closest("[data-metodo]"));
  });

  selectorPago.addEventListener("keydown", (e) => {
    if (e.key === "Enter" || e.key === " ") {
      const opcion = e.target.closest("[data-metodo]");
      if (opcion && opcion.tagName !== "BUTTON") {
        e.preventDefault();
        seleccionar(opcion);
      }
    }
  });
}

/**
 * Configura el botón de cancelación de la venta activa y vaciado de canasta.
 * Reemplaza el uso de window.confirm() por el diálogo modal accesible #modal-cancelar-venta-backdrop.
 * @param {Object} opciones
 * @param {function(): Promise<void>} opciones.onCancelar
 * @param {function(): boolean} opciones.getTieneLineas
 * @param {function(string): void} opciones.mostrarAviso
 */
export function configurarBotonCancelar({
  onCancelar,
  getTieneLineas,
  mostrarAviso,
}) {
  const btnCancelarVenta = document.getElementById("btn-cancelar-venta");
  const backdrop = document.getElementById("modal-cancelar-venta-backdrop");
  const dialogo = document.getElementById("modal-cancelar-venta-dialogo");
  const btnCerrar = document.getElementById("modal-cancelar-venta-cerrar");
  const btnAbortar = document.getElementById("btn-abortar-cancelacion");
  const btnConfirmar = document.getElementById("btn-confirmar-cancelar-venta");
  const elErrorModal = document.getElementById("modal-cancelar-error");

  if (!btnCancelarVenta) return;

  let ultimoDisparador = null;

  const abrirModalCancelar = (disparador = null) => {
    if (!backdrop) return;
    ultimoDisparador = disparador || document.activeElement || btnCancelarVenta;
    backdrop.classList.remove("hidden");
    backdrop.style.display = "flex";
    document.body.classList.add("modal-abierto");
    notificarCambioModal();
    if (elErrorModal) {
      elErrorModal.textContent = "";
      elErrorModal.style.display = "none";
    }
    if (btnConfirmar) {
      btnConfirmar.disabled = false;
    }
    if (btnAbortar) {
      btnAbortar.disabled = false;
      setTimeout(() => btnAbortar.focus(), 50);
    }
    if (btnCerrar) {
      btnCerrar.disabled = false;
    }
  };

  const cerrarModalCancelar = (opciones = {}) => {
    if (!backdrop) return;
    backdrop.classList.add("hidden");
    backdrop.style.display = "none";
    document.body.classList.remove("modal-abierto");
    notificarCambioModal();
    if (elErrorModal) {
      elErrorModal.textContent = "";
      elErrorModal.style.display = "none";
    }
    if (btnConfirmar) {
      btnConfirmar.disabled = false;
    }
    if (btnAbortar) {
      btnAbortar.disabled = false;
    }
    if (btnCerrar) {
      btnCerrar.disabled = false;
    }

    const debeRestaurar =
      opciones === false ||
      (typeof opciones === "object" &&
        opciones !== null &&
        opciones.restaurarFoco === false)
        ? false
        : true;

    if (debeRestaurar) {
      const elementoRestaurar = ultimoDisparador || btnCancelarVenta;
      if (esElementoEnfocable(elementoRestaurar)) {
        elementoRestaurar.focus();
      } else {
        const inputBuscar = document.getElementById("buscar-caja");
        if (esElementoEnfocable(inputBuscar)) {
          inputBuscar.focus();
        }
      }
    }

    ultimoDisparador = null;
  };

  // Clic en el botón principal "Cancelar venta" de la barra de acciones
  btnCancelarVenta.addEventListener("click", () => {
    const tieneLineas =
      typeof getTieneLineas === "function" ? getTieneLineas() : false;

    if (tieneLineas) {
      abrirModalCancelar(btnCancelarVenta);
    } else if (typeof mostrarAviso === "function") {
      mostrarAviso("La canasta ya se encuentra vacía.", "info");
    }
  });

  // Botón "Continuar venta" (abortar cancelación)
  if (btnAbortar) {
    btnAbortar.addEventListener("click", () =>
      cerrarModalCancelar({ restaurarFoco: true }),
    );
  }

  // Botón X de cierre
  if (btnCerrar) {
    btnCerrar.addEventListener("click", () =>
      cerrarModalCancelar({ restaurarFoco: true }),
    );
  }

  // Clic en la zona exterior del backdrop para cerrar (sin cerrar si se hace clic dentro del diálogo)
  if (backdrop) {
    backdrop.addEventListener("click", (e) => {
      if (e.target === backdrop) {
        cerrarModalCancelar({ restaurarFoco: true });
      }
    });
  }

  // Tecla Escape y Focus Trap (Tab / Shift+Tab) dentro del modal de cancelación
  document.addEventListener("keydown", (e) => {
    if (
      !backdrop ||
      backdrop.classList.contains("hidden") ||
      backdrop.style.display === "none"
    )
      return;
    if (e.key === "Escape") {
      cerrarModalCancelar({ restaurarFoco: true });
      return;
    }
    manejarFocusTrap(e, dialogo || backdrop);
  });

  // Botón "Sí, cancelar venta" (confirmar y vaciar canasta)
  if (btnConfirmar) {
    btnConfirmar.addEventListener("click", async () => {
      if (btnConfirmar.disabled) return;
      btnConfirmar.disabled = true;
      if (btnAbortar) btnAbortar.disabled = true;
      if (btnCerrar) btnCerrar.disabled = true;

      try {
        if (elErrorModal) {
          elErrorModal.textContent = "";
          elErrorModal.style.display = "none";
        }
        if (typeof onCancelar === "function") {
          await onCancelar();
        }
        cerrarModalCancelar({ restaurarFoco: false });
      } catch (error) {
        btnConfirmar.disabled = false;
        if (btnAbortar) btnAbortar.disabled = false;
        if (btnCerrar) btnCerrar.disabled = false;
        if (elErrorModal) {
          elErrorModal.textContent =
            error.message || "Error al cancelar la venta. Intenta nuevamente.";
          elErrorModal.style.display = "block";
        }
        // El modal permanece abierto ante error para permitir reintentar o abortar
      }
    });
  }
}
