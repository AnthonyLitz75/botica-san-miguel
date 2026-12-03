/**
 * modulos/pos-calculo-descuento.js — Validación y cálculo puro del modal de descuentos POS.
 * Botica San Miguel (AyE)
 */

import { formatearMoneda } from "../core/api-cliente.js";

/**
 * Calcula y valida el descuento en soles y el nuevo total para una línea.
 * @param {number} subtotal
 * @param {string} textoEntrada
 * @param {'monto'|'porcentaje'} modo
 * @returns {{ esValido: boolean, descuentoFinalSoles: number, nuevoTotal: number, mensaje: string }}
 */
export function calcularVistaPreviaDescuento(subtotal, textoEntrada, modo) {
  const texto = String(textoEntrada || "")
    .trim()
    .replace(",", ".");
  const valor = Number.parseFloat(texto);

  let esValido = true;
  let mensaje = "";
  let descuentoSoles = 0;

  if (texto === "" || Number.isNaN(valor)) {
    descuentoSoles = 0;
  } else if (valor < 0) {
    esValido = false;
    mensaje = "El descuento no puede ser un valor negativo.";
  } else if (modo === "monto") {
    if (valor > subtotal + 0.0001) {
      esValido = false;
      mensaje = `El descuento no puede superar el subtotal (${formatearMoneda(subtotal)}).`;
    } else {
      descuentoSoles = valor;
    }
  } else if (valor > 100) {
    esValido = false;
    mensaje = "El porcentaje de descuento no puede ser mayor a 100%.";
  } else {
    descuentoSoles = subtotal * (valor / 100);
  }

  descuentoSoles = Math.min(subtotal, Math.round(descuentoSoles * 100) / 100);
  const nuevoTotal = Math.max(0, subtotal - descuentoSoles);

  return {
    esValido,
    descuentoFinalSoles: descuentoSoles,
    nuevoTotal,
    mensaje,
  };
}

/**
 * Convierte el valor actual entre monto (S/) y porcentaje (%) respecto al subtotal.
 * @param {number} subtotal
 * @param {string} valorTexto
 * @param {'monto'|'porcentaje'} nuevoModo
 * @returns {string}
 */
export function convertirValorDescuento(subtotal, valorTexto, nuevoModo) {
  const valorActual =
    Number.parseFloat(String(valorTexto || "").replace(",", ".")) || 0;
  if (nuevoModo === "monto") {
    return Math.min(subtotal, subtotal * (valorActual / 100)).toFixed(2);
  }
  const pct =
    subtotal > 0
      ? Math.min(100, Math.max(0, (valorActual / subtotal) * 100))
      : 0;
  return Number.isInteger(pct) ? String(pct) : pct.toFixed(2);
}
