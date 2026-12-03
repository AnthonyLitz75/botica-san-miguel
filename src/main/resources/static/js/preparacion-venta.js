/**
 * preparacion-venta.js — Orquestador principal del Punto de Venta (Caja POS)
 * Botica San Miguel (AyE)
 */

import {
  formatearMoneda,
  formatearFecha,
  obtenerCsrf,
  SesionExpiradaError,
  MENSAJE_SESION_EXPIRADA,
} from "./core/api-cliente.js";

import {
  cargar,
  agregar,
  retirar,
  vaciarPreparacion,
  modificarCantidad,
  deshacer,
  aplicarDescuento,
  confirmar,
  peticion,
} from "./modulos/pos-api.js";

import {
  pintarEstado,
  obtenerEstadoActual,
  mostrarAlerta,
  limpiarAlerta,
  mostrarAvisoCaja,
  toggleBotonesAccion,
  actualizarVueltoEfectivo,
} from "./modulos/pos-render-canasta.js";

import { actualizarSugerencias, inicializarBuscadorMedicamentos } from "./modulos/pos-buscador-med.js";
import {
  seleccionarCliente,
  actualizarSugerenciasCliente,
  inicializarBuscadorClientes,
} from "./modulos/pos-buscador-cli.js";
import {
  configurarAtajosTeclado,
  configurarSelectorPago,
  configurarBotonCancelar,
} from "./modulos/pos-atajos.js";
import {
  inicializarModalDescuento,
  abrirModalDescuento,
  cerrarModalDescuento,
} from "./modulos/pos-modal-descuento.js";
import {
  obtenerCatalogoMedicamentos,
  obtenerCatalogoClientes,
  registrarMedicamentosPos,
} from "./modulos/pos-catalogos.js";
import {
  agregarProductoDirecto,
  manejarAgregar,
  manejarRetirar,
  manejarModificarCantidad,
  manejarDeshacer,
  manejarDescuento,
  ejecutarDescuentoDirecto,
  manejarConfirmar,
} from "./modulos/pos-acciones.js";

export {
  agregarProductoDirecto,
  manejarAgregar,
  manejarRetirar,
  manejarModificarCantidad,
  manejarDeshacer,
  manejarDescuento,
  ejecutarDescuentoDirecto,
  manejarConfirmar,
};

function manejarClicCanasta(evento) {
  const btnEditDesc = evento.target.closest(".btn-editar-descuento");
  if (btnEditDesc && btnEditDesc.dataset.id) {
    abrirModalDescuento({
      idMedicamento: btnEditDesc.dataset.id,
      nombre: btnEditDesc.dataset.nombre || "este medicamento",
      subtotal: Number.parseFloat(btnEditDesc.dataset.subtotal || "0") || 0,
      precioUnitario: Number.parseFloat(btnEditDesc.dataset.precioUnitario || "0") || 0,
      cantidad: Number.parseInt(btnEditDesc.dataset.cantidad || "1", 10) || 1,
      descuentoActual: Number.parseFloat(btnEditDesc.dataset.descuento || "0") || 0,
      onAplicar: (nuevoDescuento) => {
        void ejecutarDescuentoDirecto(btnEditDesc.dataset.id, nuevoDescuento);
      },
    });
    return;
  }

  const btnUp = evento.target.closest(".btn-step-up");
  if (btnUp && btnUp.dataset.id) {
    const nuevaCant = (Number.parseInt(btnUp.dataset.cant, 10) || 1) + 1;
    void manejarModificarCantidad(btnUp.dataset.id, nuevaCant);
    return;
  }

  const btnDown = evento.target.closest(".btn-step-down");
  if (btnDown && btnDown.dataset.id) {
    const cantActual = Number.parseInt(btnDown.dataset.cant, 10) || 1;
    if (cantActual <= 1) {
      void manejarRetirar(btnDown.dataset.id);
    } else {
      void manejarModificarCantidad(btnDown.dataset.id, cantActual - 1);
    }
    return;
  }

  const botonRetirar = evento.target.closest(".boton-retirar");
  if (botonRetirar && botonRetirar.dataset.id) {
    void manejarRetirar(botonRetirar.dataset.id);
  }
}

export function configurarEventos() {
  const formAgregar = document.getElementById("formulario-agregar");
  const botonAgregar = document.getElementById("boton-agregar");
  const botonDeshacer = document.getElementById("boton-deshacer");
  const botonConfirmar = document.getElementById("boton-confirmar");
  const cuerpoLineas = document.getElementById("cuerpo-lineas");
  const selectMedicamento = document.getElementById("select-medicamento");
  const inputCantidad = document.getElementById("input-cantidad");

  if (formAgregar) formAgregar.addEventListener("submit", (e) => { void manejarAgregar(e); });
  if (botonAgregar) botonAgregar.addEventListener("click", (e) => { void manejarAgregar(e); });
  if (botonDeshacer) botonDeshacer.addEventListener("click", () => { void manejarDeshacer(); });
  if (botonConfirmar) botonConfirmar.addEventListener("click", () => { void manejarConfirmar(); });

  if (cuerpoLineas) {
    cuerpoLineas.addEventListener("change", (evento) => {
      const campo = evento.target.closest(".input-descuento");
      if (campo && campo.dataset.id) void manejarDescuento(campo);
    });
    cuerpoLineas.addEventListener("click", manejarClicCanasta);
  }

  if (selectMedicamento) selectMedicamento.addEventListener("change", limpiarAlerta);
  if (inputCantidad) inputCantidad.addEventListener("input", limpiarAlerta);

  inicializarBuscadorMedicamentos({
    onSeleccionar: (id, cant) => { void agregarProductoDirecto(id, cant); },
    obtenerCatalogo: obtenerCatalogoMedicamentos,
    mostrarAviso: mostrarAvisoCaja,
  });

  inicializarBuscadorClientes({ obtenerCatalogoClientes });
  configurarSelectorPago({ onCambioPago: actualizarVueltoEfectivo });

  const inputEfectivo = document.getElementById("efectivo-recibido");
  if (inputEfectivo) {
    inputEfectivo.addEventListener("input", actualizarVueltoEfectivo);
  }

  configurarBotonCancelar({
    onCancelar: async () => {
      toggleBotonesAccion(true);
      try {
        const nuevoEstado = await vaciarPreparacion();
        pintarEstado(nuevoEstado, obtenerCatalogoMedicamentos());
        mostrarAvisoCaja("Venta cancelada. Canasta de mostrador vaciada.", "exito");
        const inputBuscar = document.getElementById("buscar-caja");
        if (inputBuscar) {
          inputBuscar.value = "";
          inputBuscar.focus();
        }
      } catch (error) {
        mostrarAvisoCaja(error.message, "error");
        mostrarAlerta(error.message);
        throw error;
      } finally {
        toggleBotonesAccion(false);
      }
    },
    getTieneLineas: () => {
      const actual = obtenerEstadoActual();
      return !!(actual && actual.detalles && actual.detalles.length > 0);
    },
    mostrarAviso: mostrarAvisoCaja,
  });

  configurarAtajosTeclado({
    onConfirmar: () => { void manejarConfirmar(); },
    onDeshacer: () => { void manejarDeshacer(); },
  });

  inicializarModalDescuento();
}

export async function inicializar() {
  if (typeof window !== "undefined" && Array.isArray(window.CATALOGO_MEDICAMENTOS)) {
    registrarMedicamentosPos(window.CATALOGO_MEDICAMENTOS);
  }
  configurarEventos();
  actualizarSugerencias("", obtenerCatalogoMedicamentos(), (id, cant) => {
    void agregarProductoDirecto(id, cant);
  });
  try {
    const estado = await cargar();
    pintarEstado(estado, obtenerCatalogoMedicamentos());
  } catch (error) {
    mostrarAlerta(error.message);
  }
}

if (typeof document !== "undefined") {
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", () => { void inicializar(); });
  } else {
    void inicializar();
  }
}

if (typeof window !== "undefined") {
  Object.assign(window, {
    cargar,
    agregar,
    retirar,
    vaciarPreparacion,
    modificarCantidad,
    deshacer,
    confirmar,
    aplicarDescuento,
    manejarDescuento,
    manejarConfirmar,
    pintarEstado: (st) => pintarEstado(st, obtenerCatalogoMedicamentos()),
    formatearMoneda,
    formatearFecha,
    mostrarAlerta,
    limpiarAlerta,
    manejarAgregar,
    manejarRetirar,
    manejarModificarCantidad,
    manejarDeshacer,
    toggleBotonesAccion,
    inicializar,
    peticionPreparacion: peticion,
    SesionExpiradaError,
    MENSAJE_SESION_EXPIRADA,
    actualizarSugerencias: (term) =>
      actualizarSugerencias(term, obtenerCatalogoMedicamentos(), agregarProductoDirecto),
    agregarProductoDirecto,
    mostrarAvisoCaja,
    ejecutarDescuentoDirecto,
    seleccionarCliente,
    actualizarSugerenciasCliente: (term) =>
      actualizarSugerenciasCliente(term, obtenerCatalogoClientes()),
    obtenerCsrf,
    abrirModalDescuento,
    cerrarModalDescuento,
  });
}
