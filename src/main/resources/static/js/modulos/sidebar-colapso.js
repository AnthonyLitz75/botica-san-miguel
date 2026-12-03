/**
 * sidebar-colapso.js — Alternancia de barra lateral colapsable en escritorio
 * Botica San Miguel (AyE)
 */

const CLAVE_STORAGE = "botica.sidebar.colapsada";
const CLASE_COLAPSADA = "sidebar-colapsada";

function leerEstadoColapsado() {
  try {
    return window.localStorage.getItem(CLAVE_STORAGE) === "1";
  } catch (_error) {
    return false;
  }
}

function guardarEstadoColapsado(colapsada) {
  try {
    if (colapsada) {
      window.localStorage.setItem(CLAVE_STORAGE, "1");
    } else {
      window.localStorage.removeItem(CLAVE_STORAGE);
    }
  } catch (_error) {
    // Si localStorage falla, la preferencia se mantiene solo durante la vista actual.
  }
}

function sincronizarBoton(boton, colapsada) {
  const etiqueta = colapsada ? "Expandir menú" : "Contraer menú";
  boton.setAttribute("aria-expanded", String(!colapsada));
  boton.setAttribute("aria-label", etiqueta);
  boton.setAttribute("title", etiqueta);
}

function initSidebarColapso() {
  const boton = document.getElementById("btn-alternar-sidebar");
  if (!boton) return;

  const html = document.documentElement;
  const colapsadaInicial =
    html.classList.contains(CLASE_COLAPSADA) || leerEstadoColapsado();
  html.classList.toggle(CLASE_COLAPSADA, colapsadaInicial);
  sincronizarBoton(boton, colapsadaInicial);

  boton.addEventListener("click", () => {
    const colapsada = !html.classList.contains(CLASE_COLAPSADA);
    html.classList.toggle(CLASE_COLAPSADA, colapsada);
    sincronizarBoton(boton, colapsada);
    guardarEstadoColapsado(colapsada);
  });
}

if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", initSidebarColapso);
} else {
  initSidebarColapso();
}
