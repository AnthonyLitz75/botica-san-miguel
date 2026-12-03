/**
 * modulos/pos-fila-canasta.js — Construcción segura de filas de la tabla de canasta POS.
 * Botica San Miguel (AyE)
 */

import { formatearMoneda, obtenerCsrf } from "../core/api-cliente.js";

function formatearVencimientoLote(lote) {
  const fechaStr = String(lote.fechaVencimiento || "");
  let vence = fechaStr;
  if (fechaStr.length >= 7) {
    const partes = fechaStr.split("-");
    if (partes.length >= 2) {
      vence = `${partes[1]}/${partes[0]}`;
    }
  }
  return `Lote ${lote.numeroLote} · vence ${vence}`;
}

function crearCeldaProducto(linea, catalogoMedicamentos) {
  const tdProducto = document.createElement("td");
  tdProducto.className = "col-prod";

  const spanCodigoOculto = document.createElement("span");
  spanCodigoOculto.className = "codigo-medicamento hidden";
  spanCodigoOculto.style.display = "none";
  spanCodigoOculto.textContent = linea.codigo;
  tdProducto.appendChild(spanCodigoOculto);

  const bNombre = document.createElement("b");
  bNombre.textContent = linea.nombre;
  tdProducto.appendChild(bNombre);

  const divFefo = document.createElement("div");
  divFefo.className = "fefo";

  const medCat = catalogoMedicamentos.find(
    (m) => m.idMedicamento === linea.idMedicamento || m.codigo === linea.codigo,
  );
  const presentacionTexto =
    medCat && medCat.presentacion ? medCat.presentacion : "Caja o unidades";

  const spanPres = document.createElement("span");
  spanPres.textContent = presentacionTexto;
  divFefo.appendChild(spanPres);

  const punto = document.createElement("span");
  punto.textContent = "·";
  divFefo.appendChild(punto);

  const badgeFefo = document.createElement("i");
  badgeFefo.textContent = "Vence primero";
  divFefo.appendChild(badgeFefo);

  const lotes = linea.lotesFefo || [];
  const spanLote = document.createElement("span");
  spanLote.textContent =
    lotes.length > 0
      ? lotes.map(formatearVencimientoLote).join(", ")
      : "Sin lote asignado";
  divFefo.appendChild(spanLote);

  tdProducto.appendChild(divFefo);
  return tdProducto;
}

function crearCeldaCantidad(linea) {
  const tdCantidad = document.createElement("td");
  tdCantidad.className = "col-cant c";

  const divStepper = document.createElement("div");
  divStepper.className = "stepper";

  const btnDown = document.createElement("button");
  btnDown.type = "button";
  btnDown.className = "btn-step-down";
  btnDown.dataset.id = linea.idMedicamento;
  btnDown.dataset.cant = linea.cantidad;
  btnDown.setAttribute("aria-label", "Disminuir cantidad");
  btnDown.title = "Disminuir cantidad (-1)";
  btnDown.innerHTML =
    '<svg class="ico" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true"><path d="M5 12h14"/></svg>';

  const bCantidad = document.createElement("b");
  bCantidad.textContent = String(linea.cantidad);

  const btnUp = document.createElement("button");
  btnUp.type = "button";
  btnUp.className = "btn-step-up";
  btnUp.dataset.id = linea.idMedicamento;
  btnUp.dataset.cant = linea.cantidad;
  btnUp.setAttribute("aria-label", "Aumentar cantidad");
  btnUp.title = "Aumentar cantidad (+1)";
  btnUp.innerHTML =
    '<svg class="ico" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true"><path d="M5 12h14M12 5v14"/></svg>';

  divStepper.appendChild(btnDown);
  divStepper.appendChild(bCantidad);
  divStepper.appendChild(btnUp);
  tdCantidad.appendChild(divStepper);
  return tdCantidad;
}

function crearCeldaDescuento(linea) {
  const tdDesc = document.createElement("td");
  tdDesc.className = "col-desc r";

  const descVal = Number(linea.descuento || 0);
  const btnDesc = document.createElement("button");
  btnDesc.type = "button";
  btnDesc.className = "btn-editar-descuento";
  btnDesc.dataset.id = linea.idMedicamento;
  btnDesc.dataset.descuento = descVal.toFixed(2);
  btnDesc.dataset.nombre = linea.nombre;
  btnDesc.dataset.subtotal = (
    Number(linea.cantidad) * Number(linea.precioUnitario)
  ).toFixed(2);
  btnDesc.dataset.precioUnitario = Number(linea.precioUnitario).toFixed(2);
  btnDesc.dataset.cantidad = String(linea.cantidad);
  btnDesc.title = "Clic para aplicar descuento";
  btnDesc.setAttribute(
    "aria-label",
    `Aplicar o editar descuento de ${linea.nombre}`,
  );
  if (descVal > 0) {
    btnDesc.classList.add("con-descuento");
    btnDesc.textContent = `- ${formatearMoneda(descVal)}`;
  } else {
    btnDesc.classList.add("sin-descuento");
    btnDesc.textContent = "+ Desc.";
  }
  tdDesc.appendChild(btnDesc);

  const inputDescOculto = document.createElement("input");
  inputDescOculto.type = "hidden";
  inputDescOculto.className = "input-descuento";
  inputDescOculto.dataset.id = linea.idMedicamento;
  inputDescOculto.value = descVal.toFixed(2);
  tdDesc.appendChild(inputDescOculto);

  return tdDesc;
}

function crearCeldaAccion(linea) {
  const tdAccion = document.createElement("td");
  tdAccion.className = "col-acc";

  const formBorrar = document.createElement("form");
  formBorrar.className = "m-0 inline-flex items-center justify-center";
  formBorrar.action = `/ventas/preparacion/${encodeURIComponent(linea.idMedicamento)}`;
  formBorrar.method = "POST";
  formBorrar.onsubmit = (e) => e.preventDefault();

  const csrf = obtenerCsrf();
  if (csrf && csrf.token) {
    const inputCsrf = document.createElement("input");
    inputCsrf.type = "hidden";
    inputCsrf.name = "_csrf";
    inputCsrf.value = csrf.token;
    formBorrar.appendChild(inputCsrf);
  }

  const inputMethod = document.createElement("input");
  inputMethod.type = "hidden";
  inputMethod.name = "_method";
  inputMethod.value = "DELETE";
  formBorrar.appendChild(inputMethod);

  const btnBorrar = document.createElement("button");
  btnBorrar.type = "button";
  btnBorrar.className = "ibtn dng boton-retirar";
  btnBorrar.dataset.id = linea.idMedicamento;
  btnBorrar.title = `Eliminar ${linea.nombre} de la canasta`;
  btnBorrar.setAttribute(
    "aria-label",
    `Eliminar ${linea.nombre} de la canasta`,
  );
  btnBorrar.innerHTML =
    '<svg class="ico" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 6h18"/><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6"/><path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/></svg>';

  formBorrar.appendChild(btnBorrar);
  tdAccion.appendChild(formBorrar);
  return tdAccion;
}

/**
 * Construye una fila `<tr>` completa y segura para una línea de la canasta POS.
 * @param {Object} linea
 * @param {Array<Object>} catalogoMedicamentos
 * @returns {HTMLTableRowElement}
 */
export function crearFilaCanasta(linea, catalogoMedicamentos = []) {
  const tr = document.createElement("tr");
  tr.dataset.idMedicamento = linea.idMedicamento;

  tr.appendChild(crearCeldaProducto(linea, catalogoMedicamentos));
  tr.appendChild(crearCeldaCantidad(linea));

  const tdPrecio = document.createElement("td");
  tdPrecio.className = "col-precio r";
  tdPrecio.textContent = formatearMoneda(linea.precioUnitario);
  tr.appendChild(tdPrecio);

  tr.appendChild(crearCeldaDescuento(linea));

  const tdTotal = document.createElement("td");
  tdTotal.className = "col-tot r";
  const bTotal = document.createElement("b");
  bTotal.textContent = formatearMoneda(linea.importe);
  tdTotal.appendChild(bTotal);
  tr.appendChild(tdTotal);

  tr.appendChild(crearCeldaAccion(linea));
  return tr;
}
