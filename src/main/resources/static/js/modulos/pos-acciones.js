/**
 * modulos/pos-acciones.js — Acciones de mostrador (agregar, retirar, stepper, deshacer, descuento, confirmar).
 * Botica San Miguel (AyE)
 */

import {
  cargar,
  agregar,
  retirar,
  modificarCantidad,
  deshacer,
  aplicarDescuento,
  confirmar,
} from "./pos-api.js";

import {
  pintarEstado,
  obtenerEstadoActual,
  mostrarAlerta,
  limpiarAlerta,
  mostrarAvisoCaja,
  toggleBotonesAccion,
} from "./pos-render-canasta.js";

import { actualizarSugerencias } from "./pos-buscador-med.js";
import { obtenerCatalogoMedicamentos } from "./pos-catalogos.js";

export async function agregarProductoDirecto(idMedicamento, cantidad = 1) {
  limpiarAlerta();
  mostrarAvisoCaja("");
  toggleBotonesAccion(true);
  try {
    const nuevoEstado = await agregar(idMedicamento, cantidad);
    pintarEstado(nuevoEstado, obtenerCatalogoMedicamentos());
    const inputBuscar = document.getElementById("buscar-caja");
    if (inputBuscar) {
      inputBuscar.value = "";
      actualizarSugerencias(
        "",
        obtenerCatalogoMedicamentos(),
        agregarProductoDirecto,
      );
      inputBuscar.focus();
    }
  } catch (error) {
    mostrarAvisoCaja(error.message, "error");
    mostrarAlerta(error.message);
  } finally {
    toggleBotonesAccion(false);
  }
}

export async function manejarAgregar(evento) {
  if (evento) evento.preventDefault();
  limpiarAlerta();

  const selectMedicamento = document.getElementById("select-medicamento");
  const inputCantidad = document.getElementById("input-cantidad");
  if (!selectMedicamento || !inputCantidad) return;

  const idMedicamento = selectMedicamento.value;
  const cantidad = inputCantidad.value;

  if (!idMedicamento) {
    mostrarAlerta("Por favor selecciona un medicamento de la lista.");
    return;
  }

  const cantNum = Number.parseInt(cantidad, 10);
  if (Number.isNaN(cantNum) || cantNum < 1) {
    mostrarAlerta("La cantidad debe ser un número entero mayor o igual a 1.");
    return;
  }

  toggleBotonesAccion(true);
  try {
    const nuevoEstado = await agregar(idMedicamento, cantNum);
    pintarEstado(nuevoEstado, obtenerCatalogoMedicamentos());
    inputCantidad.value = "1";
  } catch (error) {
    mostrarAlerta(error.message);
  } finally {
    toggleBotonesAccion(false);
  }
}

export async function manejarRetirar(idMedicamento) {
  limpiarAlerta();
  toggleBotonesAccion(true);
  try {
    const nuevoEstado = await retirar(idMedicamento);
    pintarEstado(nuevoEstado, obtenerCatalogoMedicamentos());
  } catch (error) {
    mostrarAlerta(error.message);
  } finally {
    toggleBotonesAccion(false);
  }
}

export async function manejarModificarCantidad(idMedicamento, cantidad) {
  limpiarAlerta();
  toggleBotonesAccion(true);
  try {
    const nuevoEstado = await modificarCantidad(idMedicamento, cantidad);
    pintarEstado(nuevoEstado, obtenerCatalogoMedicamentos());
  } catch (error) {
    mostrarAlerta(error.message);
  } finally {
    toggleBotonesAccion(false);
  }
}

export async function manejarDeshacer() {
  limpiarAlerta();
  toggleBotonesAccion(true);
  try {
    const nuevoEstado = await deshacer();
    pintarEstado(nuevoEstado, obtenerCatalogoMedicamentos());
  } catch (error) {
    mostrarAlerta(error.message);
  } finally {
    toggleBotonesAccion(false);
  }
}

export async function manejarDescuento(campo) {
  limpiarAlerta();
  const texto = String(campo.value || "").trim();
  const valor = texto === "" ? 0 : Number(texto);
  if (Number.isNaN(valor) || valor < 0) {
    mostrarAlerta("El descuento debe ser un importe mayor o igual a 0.");
    pintarEstado(obtenerEstadoActual(), obtenerCatalogoMedicamentos());
    return;
  }
  toggleBotonesAccion(true);
  try {
    pintarEstado(
      await aplicarDescuento(campo.dataset.id, valor.toFixed(2)),
      obtenerCatalogoMedicamentos(),
    );
  } catch (error) {
    mostrarAlerta(error.message);
    pintarEstado(obtenerEstadoActual(), obtenerCatalogoMedicamentos());
  } finally {
    toggleBotonesAccion(false);
  }
}

export async function ejecutarDescuentoDirecto(idMedicamento, valor) {
  limpiarAlerta();
  mostrarAvisoCaja("");
  toggleBotonesAccion(true);
  try {
    const nuevoEstado = await aplicarDescuento(idMedicamento, valor);
    pintarEstado(nuevoEstado, obtenerCatalogoMedicamentos());
  } catch (error) {
    mostrarAvisoCaja(error.message, "error");
    mostrarAlerta(error.message);
    pintarEstado(obtenerEstadoActual(), obtenerCatalogoMedicamentos());
  } finally {
    toggleBotonesAccion(false);
  }
}

export async function manejarConfirmar() {
  limpiarAlerta();
  const selectCliente = document.getElementById("select-cliente");
  const idCliente = selectCliente ? selectCliente.value : "";
  const opcionPago = document.querySelector("#selector-pago [data-metodo].on");
  const metodoPago =
    opcionPago && opcionPago.dataset.metodo
      ? opcionPago.dataset.metodo
      : "EFECTIVO";
  const estado = obtenerEstadoActual();
  const inputEfectivo = document.getElementById("efectivo-recibido");
  if (metodoPago === "EFECTIVO" && inputEfectivo) {
    const textoEfectivo = String(inputEfectivo.value || "")
      .trim()
      .replace(",", ".");
    if (textoEfectivo) {
      const recibido = Number(textoEfectivo);
      const total = Number(estado?.total || 0);
      if (Number.isNaN(recibido) || recibido < total - 0.004) {
        const msg = "El efectivo recibido es menor al total a cobrar.";
        mostrarAvisoCaja(msg, "error");
        mostrarAlerta(msg);
        inputEfectivo.focus();
        inputEfectivo.select();
        return;
      }
    }
  }
  const botonConfirmar = document.getElementById("boton-confirmar");
  const textoConfirmar = botonConfirmar
    ? botonConfirmar.querySelector("span")
    : null;
  const textoOriginal = textoConfirmar ? textoConfirmar.textContent : "";

  toggleBotonesAccion(true);
  if (botonConfirmar) {
    botonConfirmar.setAttribute("aria-busy", "true");
    if (textoConfirmar) textoConfirmar.textContent = "Confirmando venta…";
  }

  try {
    const resultado = await confirmar(
      idCliente,
      metodoPago,
      estado && estado.claveConfirmacion,
    );
    window.location.assign(`/ventas/${encodeURIComponent(resultado.idVenta)}`);
    return;
  } catch (error) {
    if (botonConfirmar) {
      botonConfirmar.removeAttribute("aria-busy");
      if (textoConfirmar && textoOriginal) {
        textoConfirmar.textContent = textoOriginal;
      }
    }
    mostrarAlerta(error.message);
    try {
      pintarEstado(await cargar(), obtenerCatalogoMedicamentos());
    } catch (_e) {
      // Conservar alerta original
    }
  }
  toggleBotonesAccion(false);
}
