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
