/**
 * modulos/pos-buscador-med.js — Buscador interactivo de medicamentos con búsqueda remota y fallback local.
 * Botica San Miguel (AyE)
 */

import { normalizarTexto, formatearMoneda } from "../core/api-cliente.js";
import { registrarMedicamentosPos } from "./pos-catalogos.js";

function limpiarYHide(contenedor, inputBuscar) {
  contenedor.replaceChildren();
  contenedor.style.display = "none";
  if (inputBuscar) inputBuscar.setAttribute("aria-expanded", "false");
}

function crearOpcionMedicamento(
  med,
  esResaltado,
  onSeleccionar,
  contenedor,
  inputBuscar,
) {
  const stock = Number(med.stockActual || 0);
  const tieneStock = stock > 0;
  const badgeClass = stock === 0 ? "bad" : stock <= 5 ? "low" : "ok";

  const div = document.createElement("div");
  div.className = `o ${esResaltado ? "hi" : ""}`;
  div.setAttribute("role", "option");
  div.setAttribute("aria-selected", esResaltado ? "true" : "false");
  div.dataset.id = med.idMedicamento;
  div.dataset.codigo = med.codigo;
  div.style.cursor = tieneStock ? "pointer" : "not-allowed";
  if (!tieneStock) div.style.opacity = "0.6";

  const chip = document.createElement("span");
  chip.className = "chip mono";
  chip.textContent = med.codigo;
  div.appendChild(chip);

  const info = document.createElement("div");
  const bold = document.createElement("b");
  bold.textContent = med.nombre;
  info.appendChild(bold);
  if (med.concentracion)
    info.appendChild(document.createTextNode(" " + med.concentracion));

  const small = document.createElement("small");
  if (tieneStock) {
    const pres = med.presentacion || "Caja de unidades";
    small.textContent = med.loteFefoSugerido
      ? `${pres} · lote ${med.loteFefoSugerido}`
      : `${pres} · Stock: ${stock} (FEFO automático en canasta)`;
  } else {
    small.textContent = "Sin stock disponible";
  }
  info.appendChild(small);
  div.appendChild(info);

  const numSpan = document.createElement("span");
  numSpan.className = `num ${badgeClass}`;
  numSpan.style.marginLeft = "auto";
  numSpan.textContent = String(stock);
  div.appendChild(numSpan);

  const precioB = document.createElement("b");
  precioB.style.width = "70px";
  precioB.style.textAlign = "right";
  precioB.textContent = formatearMoneda(med.precioVenta);
  div.appendChild(precioB);

  if (tieneStock) {
    div.addEventListener("click", () => {
      void onSeleccionar(med.idMedicamento, 1);
      limpiarYHide(contenedor, inputBuscar);
    });
  }
  return div;
}

/**
 * Renderiza la lista de sugerencias flotantes para un término y resultados ya filtrados o catálogo local.
 */
export function renderizarSugerencias(termino, resultados, onSeleccionar) {
  const contenedor = document.getElementById("sugerencias-caja");
  const inputBuscar = document.getElementById("buscar-caja");
  if (!contenedor) return;

  if (!termino || termino.trim() === "") {
    limpiarYHide(contenedor, inputBuscar);
    return;
  }

  contenedor.replaceChildren();
  if (!resultados || resultados.length === 0) {
    const vacio = document.createElement("div");
    vacio.style.padding = "14px";
    vacio.style.color = "var(--ink-3, #5b6d66)";
    vacio.style.fontSize = "13px";
    vacio.style.textAlign = "center";
    vacio.textContent = `No se encontraron medicamentos coincidentes con "${termino}".`;
    contenedor.appendChild(vacio);
    contenedor.style.display = "block";
    if (inputBuscar) inputBuscar.setAttribute("aria-expanded", "true");
    return;
  }

  let primerConStock = false;
  resultados.slice(0, 8).forEach((med) => {
    const stock = Number(med.stockActual || 0);
    const esResaltado = stock > 0 && !primerConStock;
    if (esResaltado) primerConStock = true;
    contenedor.appendChild(
      crearOpcionMedicamento(
        med,
        esResaltado,
        onSeleccionar,
        contenedor,
        inputBuscar,
      ),
    );
  });

  if (inputBuscar) inputBuscar.setAttribute("aria-expanded", "true");
  contenedor.style.display = "block";
}

export function actualizarSugerencias(termino, catalogo = [], onSeleccionar) {
  const query = normalizarTexto(termino);
  if (!query || query.trim() === "") {
    renderizarSugerencias("", [], onSeleccionar);
    return;
  }
  const resultados = catalogo.filter((med) =>
    normalizarTexto(
      `${med.codigo} ${med.nombre} ${med.concentracion || ""} ${med.presentacion || ""}`,
    ).includes(query),
  );
  renderizarSugerencias(termino, resultados, onSeleccionar);
}

/**
 * Inicializa el buscador predictivo de medicamentos con debounce remoto (220 ms) y AbortController.
 */
export function inicializarBuscadorMedicamentos({
  onSeleccionar,
  obtenerCatalogo,
  mostrarAviso,
}) {
  const inputBuscarCaja = document.getElementById("buscar-caja");
  if (!inputBuscarCaja) return;

  let timerDebounce = null;
  let controladorAbort = null;

  async function ejecutarBusqueda(termino) {
    if (!termino || termino.trim() === "") {
      actualizarSugerencias("", [], onSeleccionar);
      return;
    }

    if (
      typeof window !== "undefined" &&
      Array.isArray(window.CATALOGO_MEDICAMENTOS)
    ) {
      actualizarSugerencias(
        termino,
        window.CATALOGO_MEDICAMENTOS,
        onSeleccionar,
      );
      return;
    }

    if (controladorAbort) controladorAbort.abort();
    controladorAbort = new AbortController();

    try {
      const url = `/ventas/preparacion/medicamentos?buscar=${encodeURIComponent(termino.trim())}&limit=15`;
      const resp = await fetch(url, {
        headers: { Accept: "application/json" },
        signal: controladorAbort.signal,
      });
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      const lista = await resp.json();
      registrarMedicamentosPos(lista);
      renderizarSugerencias(termino, lista, onSeleccionar);
    } catch (err) {
      if (err && err.name === "AbortError") return;
      actualizarSugerencias(termino, obtenerCatalogo(), onSeleccionar);
    }
  }

  inputBuscarCaja.addEventListener("input", (e) => {
    if (typeof mostrarAviso === "function") mostrarAviso("");
    const valor = e.target.value;
    clearTimeout(timerDebounce);
    if (!valor || valor.trim() === "") {
      if (controladorAbort) controladorAbort.abort();
      actualizarSugerencias("", [], onSeleccionar);
      return;
    }
    timerDebounce = setTimeout(() => {
      void ejecutarBusqueda(valor);
    }, 220);
  });

  document.addEventListener("click", (e) => {
    const cont = document.getElementById("sugerencias-caja");
    if (
      cont &&
      !inputBuscarCaja.contains(e.target) &&
      !cont.contains(e.target)
    ) {
      cont.style.display = "none";
      inputBuscarCaja.setAttribute("aria-expanded", "false");
    }
  });

  inputBuscarCaja.addEventListener("focus", () => {
    if (inputBuscarCaja.value.trim() !== "") {
      void ejecutarBusqueda(inputBuscarCaja.value);
    }
  });

  inputBuscarCaja.addEventListener("keydown", async (e) => {
    if (e.isComposing || e.keyCode === 229) return;
    const cont = document.getElementById("sugerencias-caja");
    const items = cont
      ? Array.from(cont.querySelectorAll(".o:not([style*='not-allowed'])"))
      : [];

    if (e.key === "ArrowDown" || e.key === "ArrowUp") {
      e.preventDefault();
      if (items.length === 0) return;
      const idx = items.findIndex((it) => it.classList.contains("hi"));
      items.forEach((it) => {
        it.classList.remove("hi");
        it.setAttribute("aria-selected", "false");
      });
      const nuevo =
        e.key === "ArrowDown"
          ? (idx + 1) % items.length
          : (idx - 1 + items.length) % items.length;
      items[nuevo].classList.add("hi");
      items[nuevo].setAttribute("aria-selected", "true");
      items[nuevo].scrollIntoView({ block: "nearest" });
    } else if (e.key === "Escape") {
      if (cont) {
        cont.style.display = "none";
        inputBuscarCaja.setAttribute("aria-expanded", "false");
      }
    } else if (e.key === "Enter") {
      e.preventDefault();
      if (timerDebounce) {
        clearTimeout(timerDebounce);
        timerDebounce = null;
        await ejecutarBusqueda(inputBuscarCaja.value);
      }
      const contActual = document.getElementById("sugerencias-caja");
      const itemsActuales = contActual
        ? Array.from(
            contActual.querySelectorAll(".o:not([style*='not-allowed'])"),
          )
        : [];
      const itemResaltado = contActual
        ? contActual.querySelector(".o.hi")
        : null;
      const elegido =
        itemResaltado && itemResaltado.dataset.id
          ? itemResaltado
          : itemsActuales[0];

      if (elegido && elegido.dataset.id) {
        void onSeleccionar(elegido.dataset.id, 1);
        if (contActual) limpiarYHide(contActual, inputBuscarCaja);
      } else if (typeof mostrarAviso === "function") {
        mostrarAviso("No hay medicamentos disponibles con stock para agregar.");
      }
    }
  });
}
