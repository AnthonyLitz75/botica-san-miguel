/**
 * sidebar-movil.js — Módulo de Drawer Off-Canvas y Accesibilidad Modal (H-05)
 * Botica San Miguel (AyE)
 */

import { manejarFocusTrap } from "../core/focus-trap.js";

function initSidebarMovil() {
  const sidebar =
    document.getElementById("sidebar-lateral") ||
    document.querySelector("aside.inventario-lateral");
  const disparador =
    document.getElementById("btn-abrir-sidebar") ||
    document.querySelector('[aria-controls="sidebar-lateral"]');
  const btnCerrar =
    document.getElementById("btn-cerrar-sidebar") ||
    sidebar?.querySelector('[aria-label*="cerrar" i]');
  let backdrop =
    document.getElementById("sidebar-backdrop") ||
    document.querySelector(".sidebar-backdrop");
  const areaFondo = document.querySelector(".inventario-area");

  if (!sidebar && !disparador) return;

  if (!backdrop) {
    backdrop = document.createElement("div");
    backdrop.id = "sidebar-backdrop";
    backdrop.className = "sidebar-backdrop";
    backdrop.setAttribute("aria-hidden", "true");
    document.body.appendChild(backdrop);
  }

  let sidebarAbierto = false;
  let ultimoElementoEnfocado = null;

  function hayModalNegocioActivo() {
    const modalGenerico = document.querySelector(
      '.modal.activo, dialog[open], [role="dialog"].activo:not(#sidebar-lateral)',
    );
    if (
      modalGenerico &&
      window.getComputedStyle(modalGenerico).display !== "none"
    ) {
      return true;
    }
    const modalCancelar = document.getElementById(
      "modal-cancelar-venta-backdrop",
    );
    if (
      modalCancelar &&
      window.getComputedStyle(modalCancelar).display !== "none"
    ) {
      return true;
    }
    const modalDescuento = document.getElementById("modal-descuento-backdrop");
    if (
      modalDescuento &&
      window.getComputedStyle(modalDescuento).display !== "none"
    ) {
      return true;
    }
    return document.body.classList.contains("modal-abierto") && !sidebarAbierto;
  }

  function actualizarEstadoDisparador() {
    if (!disparador) return;
    if (hayModalNegocioActivo()) {
      disparador.setAttribute("disabled", "true");
      disparador.style.pointerEvents = "none";
      disparador.setAttribute("aria-hidden", "true");
    } else if (!sidebarAbierto) {
      disparador.removeAttribute("disabled");
      disparador.style.pointerEvents = "";
      disparador.removeAttribute("aria-hidden");
    }
  }

  function abrirSidebar() {
    if (sidebarAbierto || hayModalNegocioActivo() || !sidebar) return;

    ultimoElementoEnfocado = document.activeElement;
    sidebar.classList.add("sidebar-abierto");
    sidebar.classList.remove("hidden");
    backdrop.classList.add("activo");
    sidebar.setAttribute("role", "dialog");
    sidebar.setAttribute("aria-modal", "true");
    if (disparador) disparador.setAttribute("aria-expanded", "true");

    if (areaFondo) {
      areaFondo.setAttribute("inert", "");
      areaFondo.setAttribute("aria-hidden", "true");
    }

    document.body.style.overflow = "hidden";
    document.body.classList.add("sidebar-abierto");
    sidebarAbierto = true;

    const controlInicial =
      btnCerrar || sidebar.querySelector("a[href], button");
    if (controlInicial) controlInicial.focus();
  }

  function cerrarSidebar() {
    if (!sidebarAbierto || !sidebar) return;

    sidebar.classList.remove("sidebar-abierto");
    backdrop.classList.remove("activo");
    sidebar.removeAttribute("role");
    sidebar.removeAttribute("aria-modal");
    if (disparador) disparador.setAttribute("aria-expanded", "false");

    if (areaFondo) {
      areaFondo.removeAttribute("inert");
      areaFondo.removeAttribute("aria-hidden");
    }

    document.body.style.overflow = "";
    document.body.classList.remove("sidebar-abierto");
    sidebarAbierto = false;
    actualizarEstadoDisparador();

    const objetivoFoco = disparador || ultimoElementoEnfocado;
    if (objetivoFoco && typeof objetivoFoco.focus === "function") {
      objetivoFoco.focus();
    }
  }

  if (disparador) {
    disparador.addEventListener("click", (e) => {
      e.preventDefault();
      if (sidebarAbierto) cerrarSidebar();
      else abrirSidebar();
    });
  }

  if (btnCerrar) {
    btnCerrar.addEventListener("click", (e) => {
      e.preventDefault();
      cerrarSidebar();
    });
  }

  if (backdrop) {
    backdrop.addEventListener("click", cerrarSidebar);
  }

  if (sidebar) {
    sidebar.addEventListener("click", (e) => {
      const enlace = e.target.closest("a[href]");
      if (enlace && !enlace.getAttribute("href").startsWith("#")) {
        cerrarSidebar();
      }
    });
  }

  document.addEventListener(
    "keydown",
    (e) => {
      if (!sidebarAbierto) return;

      if (e.key === "Escape") {
        e.preventDefault();
        e.stopPropagation();
        cerrarSidebar();
        return;
      }

      if (e.key === "F2" || e.key === "F4" || e.key === "F9") {
        e.preventDefault();
        e.stopPropagation();
        return;
      }

      manejarFocusTrap(e, sidebar);
    },
    true,
  );

  window.addEventListener("resize", () => {
    if (window.innerWidth > 1024 && sidebarAbierto) {
      cerrarSidebar();
    }
  });

  document.addEventListener("botica:modal-cambio", actualizarEstadoDisparador);
  const bodyObserver = new MutationObserver(actualizarEstadoDisparador);
  bodyObserver.observe(document.body, {
    attributes: true,
    attributeFilter: ["class"],
  });
}

if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", initSidebarMovil);
} else {
  initSidebarMovil();
}
