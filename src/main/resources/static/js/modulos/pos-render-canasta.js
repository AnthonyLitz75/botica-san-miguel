/**
 * modulos/pos-render-canasta.js — Renderizado seguro del DOM para la canasta de venta (Punto de Venta)
 * Botica San Miguel (AyE)
 * Renderizado sin innerHTML arbitrario en contenido de usuario (RNF-002, CA-2.4).
 */

import {
  formatearMoneda,
  MENSAJE_SESION_EXPIRADA,
} from "../core/api-cliente.js";
import { crearFilaCanasta } from "./pos-fila-canasta.js";

let estadoActual = null;

/**
 * Obtiene la referencia local del último estado de la preparación.
 * @returns {Object|null}
 */
export function obtenerEstadoActual() {
  return estadoActual;
}

/**
 * Muestra el panel de alertas superior con soporte seguro para sesión expirada.
 * @param {string} mensaje
 */
export function mostrarAlerta(mensaje) {
  const zonaAlertas = document.getElementById("zona-alertas");
  const textoAlerta = document.getElementById("texto-alerta");
  if (zonaAlertas && textoAlerta) {
    textoAlerta.textContent = mensaje || "Ocurrió un error inesperado.";
    if (mensaje === MENSAJE_SESION_EXPIRADA) {
      textoAlerta.appendChild(document.createTextNode(" "));
      const enlace = document.createElement("a");
      enlace.href = "/login";
      enlace.className = "font-semibold underline";
      enlace.textContent = "Iniciar sesión";
      textoAlerta.appendChild(enlace);
    }
    zonaAlertas.classList.remove("hidden");
  }
}

/**
 * Limpia y oculta el panel de alertas superior.
 */
export function limpiarAlerta() {
  const zonaAlertas = document.getElementById("zona-alertas");
  const textoAlerta = document.getElementById("texto-alerta");
  if (zonaAlertas && textoAlerta) {
    textoAlerta.textContent = "";
    zonaAlertas.classList.add("hidden");
  }
}

const CLASES_AVISO = {
  info: "aviso-caja--info",
  exito: "aviso-caja--exito",
  error: "aviso-caja--error",
};

/**
 * Muestra u oculta avisos informativos contextuales dentro de la caja POS.
 * @param {string} mensaje
 * @param {"info"|"exito"|"error"} [tipo="info"]
 */
export function mostrarAvisoCaja(mensaje, tipo = "info") {
  const avisoCaja = document.getElementById("aviso-caja");
  if (!avisoCaja) return;
  avisoCaja.classList.remove(
    "aviso-caja--info",
    "aviso-caja--exito",
    "aviso-caja--error",
  );
  if (mensaje) {
    const clave = CLASES_AVISO[tipo] ? tipo : "info";
    avisoCaja.classList.add("aviso-caja", CLASES_AVISO[clave]);
    avisoCaja.classList.remove("hidden");
    avisoCaja.setAttribute("role", clave === "error" ? "alert" : "status");
    avisoCaja.textContent = mensaje;
    avisoCaja.style.display = "block";
  } else {
    avisoCaja.classList.add("aviso-caja", "aviso-caja--info", "hidden");
    avisoCaja.setAttribute("role", "status");
    avisoCaja.textContent = "";
    avisoCaja.style.display = "none";
  }
}

/**
 * Actualiza el bloque de cálculo de vuelto para pagos en efectivo.
 */
export function actualizarVueltoEfectivo() {
  const bloque = document.getElementById("bloque-efectivo-vuelto");
  const inputEfectivo = document.getElementById("efectivo-recibido");
  const salidaVuelto = document.getElementById("vuelto-calculado");
  if (!bloque || !salidaVuelto) return;

  const opcionPago = document.querySelector("#selector-pago [data-metodo].on");
  const metodo = opcionPago?.dataset.metodo || "EFECTIVO";
  const esEfectivo = metodo === "EFECTIVO";
  bloque.classList.toggle("hidden", !esEfectivo);
  if (!esEfectivo) return;

  const texto = inputEfectivo
    ? String(inputEfectivo.value || "")
        .trim()
        .replace(",", ".")
    : "";
  if (!texto) {
    salidaVuelto.textContent = "Monto exacto";
    salidaVuelto.style.color = "var(--ink-3, #5b6d66)";
    return;
  }

  const recibido = Number(texto);
  const total = Number(estadoActual?.total || 0);
  if (Number.isNaN(recibido) || recibido < 0) {
    salidaVuelto.textContent = "Importe inválido";
    salidaVuelto.style.color = "var(--rose, #be123c)";
    return;
  }

  const diferencia = recibido - total;
  if (diferencia < -0.004) {
    salidaVuelto.textContent = `Falta ${formatearMoneda(Math.abs(diferencia))}`;
    salidaVuelto.style.color = "var(--rose, #be123c)";
  } else {
    salidaVuelto.textContent = formatearMoneda(Math.max(0, diferencia));
    salidaVuelto.style.color = "var(--pine-700, #166a55)";
  }
}

/**
 * Bloquea o desbloquea controles de acción durante peticiones activas (RF-007).
 * @param {boolean} bloqueado
 */
export function toggleBotonesAccion(bloqueado) {
  const botonAgregar = document.getElementById("boton-agregar");
  const botonDeshacer = document.getElementById("boton-deshacer");
  const botonConfirmar = document.getElementById("boton-confirmar");
  const botonesRetirar = document.querySelectorAll(
    ".boton-retirar, button[title*='Eliminar']",
  );
  const botonesStepper = document.querySelectorAll(
    ".btn-step-up, .btn-step-down, .btn-editar-descuento",
  );
  const camposDescuento = document.querySelectorAll(".input-descuento");

  camposDescuento.forEach((campo) => {
    campo.disabled = bloqueado;
  });

  if (botonAgregar) botonAgregar.disabled = bloqueado;

  if (botonConfirmar) {
    const tieneLineas = !!(
      estadoActual &&
      estadoActual.detalles &&
      estadoActual.detalles.length > 0
    );
    botonConfirmar.disabled = bloqueado || !tieneLineas;
  }

  const btnCancelarVenta = document.getElementById("btn-cancelar-venta");
  if (btnCancelarVenta) btnCancelarVenta.disabled = bloqueado;

  botonesRetirar.forEach((btn) => {
    btn.disabled = bloqueado;
  });
  botonesStepper.forEach((btn) => {
    btn.disabled = bloqueado;
  });

  if (botonDeshacer) {
    botonDeshacer.disabled = bloqueado
      ? true
      : !(estadoActual && estadoActual.puedeDeshacer);
  }
}

/**
 * Renderiza el estado completo de la preparación en la interfaz.
 * @param {Object} estado
 * @param {Array<Object>} [catalogoMedicamentos=[]]
 */
export function pintarEstado(estado, catalogoMedicamentos = []) {
  if (!estado) return;
  estadoActual = estado;

  const estadoVacio = document.getElementById("estado-vacio");
  const contenedorTabla = document.getElementById("contenedor-tabla");
  const cuerpoLineas = document.getElementById("cuerpo-lineas");
  const totalVenta = document.getElementById("total-venta");
  const botonDeshacer = document.getElementById("boton-deshacer");

  const detalles = estado.detalles || [];
  const tieneLineas = detalles.length > 0;

  if (totalVenta) totalVenta.textContent = formatearMoneda(estado.total);

  const totalUnidades = detalles.reduce(
    (acc, l) => acc + (Number(l.cantidad) || 0),
    0,
  );
  const subtotalCant = document.getElementById("subtotal-cant");
  if (subtotalCant) subtotalCant.textContent = String(totalUnidades);

  const subtotalVenta = document.getElementById("subtotal-venta");
  if (subtotalVenta) {
    subtotalVenta.textContent = formatearMoneda(
      estado.subtotal ?? estado.total,
    );
  }

  const descuentoVenta = document.getElementById("descuento-venta");
  if (descuentoVenta) {
    const descVal = Number(estado.descuentoTotal) || 0;
    if (descVal > 0) {
      descuentoVenta.textContent = "- " + formatearMoneda(descVal);
      descuentoVenta.style.color = "var(--rose, #be123c)";
    } else {
      descuentoVenta.textContent = "—";
      descuentoVenta.style.color = "inherit";
    }
  }

  const contadorPila = document.getElementById("contador-pila");
  if (botonDeshacer) {
    const puede = Boolean(estado.puedeDeshacer);
    botonDeshacer.disabled = !puede;
    botonDeshacer.style.opacity = puede ? "1" : "0.4";
    botonDeshacer.style.cursor = puede ? "pointer" : "not-allowed";
    if (contadorPila) contadorPila.textContent = "";
  }

  const botonConfirmar = document.getElementById("boton-confirmar");
  if (botonConfirmar) {
    botonConfirmar.disabled = !tieneLineas;
    botonConfirmar.className = "btn p lg";
    botonConfirmar.style.opacity = tieneLineas ? "1" : "0.45";
    botonConfirmar.style.cursor = tieneLineas ? "pointer" : "not-allowed";
  }

  const btnCancelarVenta = document.getElementById("btn-cancelar-venta");
  if (btnCancelarVenta) {
    btnCancelarVenta.style.opacity = "1";
    btnCancelarVenta.style.cursor = "pointer";
  }

  const contadorCanasta = document.getElementById("contador-canasta");
  if (contadorCanasta) {
    contadorCanasta.textContent = `${detalles.length} ${detalles.length === 1 ? "producto" : "productos"}`;
  }

  if (estadoVacio) estadoVacio.classList.toggle("hidden", tieneLineas);
  if (contenedorTabla) contenedorTabla.classList.toggle("hidden", !tieneLineas);

  if (cuerpoLineas) {
    const activeEl = document.activeElement;
    let focusedStepSelector = null;
    if (activeEl && activeEl.dataset && activeEl.dataset.id) {
      if (activeEl.classList.contains("btn-step-up")) {
        focusedStepSelector = `.btn-step-up[data-id="${activeEl.dataset.id}"]`;
      } else if (activeEl.classList.contains("btn-step-down")) {
        focusedStepSelector = `.btn-step-down[data-id="${activeEl.dataset.id}"]`;
      }
    }

    cuerpoLineas.replaceChildren();
    detalles.forEach((linea) => {
      cuerpoLineas.appendChild(crearFilaCanasta(linea, catalogoMedicamentos));
    });

    if (focusedStepSelector) {
      const elToFocus = cuerpoLineas.querySelector(focusedStepSelector);
      if (elToFocus) elToFocus.focus();
    }
  }

  actualizarVueltoEfectivo();
}
