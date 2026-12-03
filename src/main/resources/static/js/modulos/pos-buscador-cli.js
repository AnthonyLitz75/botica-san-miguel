/**
 * modulos/pos-buscador-cli.js — Buscador predictivo remoto de clientes y tarjeta activa (.cli)
 * Botica San Miguel (AyE)
 */

import { normalizarTexto } from "../core/api-cliente.js";

function asegurarOpcionSelect(selectCliente, cliente) {
  if (!selectCliente || !cliente || !cliente.idCliente) return;
  const idStr = String(cliente.idCliente);
  const existe = Array.from(selectCliente.options).some(
    (opt) => opt.value === idStr,
  );
  if (!existe) {
    const opt = document.createElement("option");
    opt.value = idStr;
    opt.textContent = `${cliente.nombreCompleto || ""} — ${cliente.tipoDocumento || ""} ${cliente.numeroDocumento || ""}`;
    selectCliente.appendChild(opt);
  }
}

export function seleccionarCliente(cliente) {
  const inputCliente = document.getElementById("cliente-caja");
  const selectCliente = document.getElementById("select-cliente");
  const nombreMostrado = document.getElementById("nombre-cliente-mostrado");
  const docMostrado = document.getElementById("doc-cliente-mostrado");
  const badgeMostrado = document.getElementById("badge-cliente-mostrado");
  const contenedorSugg = document.getElementById("sugerencias-cliente");

  if (contenedorSugg) contenedorSugg.style.display = "none";
  if (inputCliente) inputCliente.setAttribute("aria-expanded", "false");

  if (cliente && cliente.idCliente) {
    asegurarOpcionSelect(selectCliente, cliente);
    if (inputCliente) inputCliente.value = cliente.nombreCompleto;
    if (selectCliente) selectCliente.value = String(cliente.idCliente);
    if (nombreMostrado) nombreMostrado.textContent = cliente.nombreCompleto;
    if (docMostrado) {
      const doc =
        `${cliente.tipoDocumento ? cliente.tipoDocumento + " " : ""}${cliente.numeroDocumento || ""}`.trim();
      const compras = Number(cliente.compras ?? cliente.numeroCompras ?? 0);
      const detalleCompras =
        compras === 0
          ? "Cliente nuevo"
          : compras === 1
            ? "1 compra"
            : `${compras} compras`;
      docMostrado.textContent = doc
        ? `${doc} · ${detalleCompras}`
        : detalleCompras;
    }
    if (badgeMostrado) {
      if (cliente.esFrecuente) {
        badgeMostrado.textContent = "Frecuente";
        badgeMostrado.className = "badge t-ok";
        badgeMostrado.style.display = "";
        badgeMostrado.style.marginLeft = "auto";
      } else {
        badgeMostrado.textContent = "";
        badgeMostrado.style.display = "none";
      }
    }
  } else {
    if (selectCliente) selectCliente.value = "";
    if (nombreMostrado) nombreMostrado.textContent = "Público general";
    if (docMostrado)
      docMostrado.textContent = "Sin registro o cliente eventual";
    if (badgeMostrado) {
      badgeMostrado.textContent = "Mostrador";
      badgeMostrado.className = "badge t-ok";
      badgeMostrado.style.display = "";
      badgeMostrado.style.marginLeft = "auto";
    }
  }
}

export function renderizarSugerenciasCliente(termino, resultados) {
  const contenedor = document.getElementById("sugerencias-cliente");
  const inputCliente = document.getElementById("cliente-caja");
  if (!contenedor) return;

  if (!termino || !termino.trim()) {
    contenedor.replaceChildren();
    contenedor.style.display = "none";
    if (inputCliente) inputCliente.setAttribute("aria-expanded", "false");
    seleccionarCliente(null);
    return;
  }

  contenedor.replaceChildren();
  if (!resultados || resultados.length === 0) {
    const vacio = document.createElement("div");
    vacio.style.padding = "10px 14px";
    vacio.style.color = "var(--ink-3)";
    vacio.style.fontSize = "12px";
    vacio.textContent = `No se encontraron clientes con "${termino}".`;
    contenedor.appendChild(vacio);
    contenedor.style.display = "block";
    if (inputCliente) inputCliente.setAttribute("aria-expanded", "true");
    return;
  }

  resultados.slice(0, 5).forEach((c, index) => {
    const div = document.createElement("div");
    div.className = `o ${index === 0 ? "hi" : ""}`;
    div.setAttribute("role", "option");
    div.setAttribute("aria-selected", index === 0 ? "true" : "false");
    div.style.cursor = "pointer";
    div.style.padding = "8px 12px";
    div.style.display = "flex";
    div.style.alignItems = "center";
    div.style.gap = "8px";
    div.style.borderBottom = "1px solid #edf1ef";

    const chip = document.createElement("span");
    chip.className = "chip mono text-xs";
    chip.textContent = `${c.tipoDocumento} ${c.numeroDocumento}`;
    div.appendChild(chip);

    const nomB = document.createElement("b");
    nomB.className = "text-xs";
    nomB.textContent = c.nombreCompleto;
    div.appendChild(nomB);

    div.addEventListener("click", () => seleccionarCliente(c));
    contenedor.appendChild(div);
  });

  if (inputCliente) inputCliente.setAttribute("aria-expanded", "true");
  contenedor.style.display = "block";
}

export function actualizarSugerenciasCliente(termino, catalogoClientes = []) {
  const query = normalizarTexto(termino);
  if (!query) {
    renderizarSugerenciasCliente("", []);
    return;
  }
  const resultados = catalogoClientes.filter((c) =>
    normalizarTexto(
      `${c.numeroDocumento} ${c.nombreCompleto} ${c.tipoDocumento}`,
    ).includes(query),
  );
  renderizarSugerenciasCliente(termino, resultados);
}

export function inicializarBuscadorClientes({ obtenerCatalogoClientes }) {
  const inputCliente = document.getElementById("cliente-caja");
  const contenedorSuggCli = document.getElementById("sugerencias-cliente");
  if (!inputCliente) return;

  let timerDebounce = null;
  let controladorAbort = null;

  async function ejecutarBusquedaCliente(termino) {
    if (!termino || !termino.trim()) {
      renderizarSugerenciasCliente("", []);
      return;
    }
    if (
      typeof window !== "undefined" &&
      Array.isArray(window.CATALOGO_CLIENTES)
    ) {
      actualizarSugerenciasCliente(termino, window.CATALOGO_CLIENTES);
      return;
    }
    if (controladorAbort) controladorAbort.abort();
    controladorAbort = new AbortController();

    try {
      const url = `/ventas/preparacion/clientes?buscar=${encodeURIComponent(termino.trim())}&limit=15`;
      const resp = await fetch(url, {
        headers: { Accept: "application/json" },
        signal: controladorAbort.signal,
      });
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      const lista = await resp.json();
      renderizarSugerenciasCliente(termino, lista);
    } catch (err) {
      if (err && err.name === "AbortError") return;
      actualizarSugerenciasCliente(termino, obtenerCatalogoClientes());
    }
  }

  inputCliente.addEventListener("input", (e) => {
    const valor = e.target.value;
    clearTimeout(timerDebounce);
    if (!valor || !valor.trim()) {
      if (controladorAbort) controladorAbort.abort();
      renderizarSugerenciasCliente("", []);
      return;
    }
    timerDebounce = setTimeout(() => {
      void ejecutarBusquedaCliente(valor);
    }, 220);
  });

  inputCliente.addEventListener("keydown", async (e) => {
    if (e.isComposing || e.keyCode === 229) return;
    const items = contenedorSuggCli
      ? Array.from(contenedorSuggCli.querySelectorAll(".o"))
      : [];

    if (e.key === "ArrowDown" || e.key === "ArrowUp") {
      if (items.length === 0) return;
      e.preventDefault();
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
    } else if (e.key === "Enter") {
      e.preventDefault();
      if (timerDebounce) {
        clearTimeout(timerDebounce);
        timerDebounce = null;
        await ejecutarBusquedaCliente(inputCliente.value);
      }
      if (contenedorSuggCli) {
        const activo =
          contenedorSuggCli.querySelector(".o.hi") ||
          contenedorSuggCli.querySelector(".o");
        if (activo) activo.click();
      }
    } else if (e.key === "Escape") {
      if (contenedorSuggCli) {
        contenedorSuggCli.style.display = "none";
        inputCliente.setAttribute("aria-expanded", "false");
      }
    }
  });

  document.addEventListener("click", (e) => {
    if (
      contenedorSuggCli &&
      !inputCliente.contains(e.target) &&
      !contenedorSuggCli.contains(e.target)
    ) {
      contenedorSuggCli.style.display = "none";
      inputCliente.setAttribute("aria-expanded", "false");
    }
  });

  const selectCliente = document.getElementById("select-cliente");
  if (selectCliente) {
    selectCliente.addEventListener("change", () => {
      const val = selectCliente.value;
      if (!val) {
        seleccionarCliente(null);
        return;
      }
      const catalogo =
        typeof obtenerCatalogoClientes === "function"
          ? obtenerCatalogoClientes()
          : [];
      const encontrado = catalogo.find(
        (c) => String(c.idCliente) === String(val),
      );
      if (encontrado) {
        seleccionarCliente(encontrado);
      } else {
        const opt = selectCliente.options[selectCliente.selectedIndex];
        if (opt && opt.text) {
          const partes = opt.text.split("—");
          seleccionarCliente({
            idCliente: val,
            nombreCompleto: partes[0] ? partes[0].trim() : opt.text,
            tipoDocumento: "",
            numeroDocumento: partes[1] ? partes[1].trim() : "",
          });
        }
      }
    });
  }
}
