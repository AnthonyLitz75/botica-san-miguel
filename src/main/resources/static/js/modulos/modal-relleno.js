/**
 * modulos/modal-relleno.js — Precarga y restauración de formularios modales (crear / editar / subcategoría).
 * Botica San Miguel (AyE)
 */

import { limpiarErroresModal } from "./modales-ajax.js";

function asignarValor(modal, selector, valor) {
  const el = modal.querySelector(selector);
  if (el && valor !== undefined) {
    el.value = valor;
  }
  return el;
}

function configurarSoloLectura(el, bloquear) {
  if (!el) return;
  if (bloquear) {
    el.setAttribute("readonly", "true");
    el.classList.add("bg-gray-100", "cursor-default");
  } else {
    el.removeAttribute("readonly");
    el.classList.remove("bg-gray-100", "cursor-not-allowed", "cursor-default");
  }
}

function sincronizarToggleDocumento(modal, tipo) {
  modal.querySelectorAll(".btn-toggle-doc").forEach((btn) => {
    const activo = btn.dataset.tipo === tipo;
    btn.classList.toggle("on", activo);
    btn.setAttribute("aria-pressed", activo ? "true" : "false");
  });
}

function poblarModoEditar(modal, disparador) {
  const ds = disparador.dataset;
  // Medicamentos
  if (ds.codigo !== undefined) {
    const inpCod = asignarValor(modal, "#modal-codigo-med", ds.codigo);
    configurarSoloLectura(inpCod, true);
  }
  asignarValor(modal, "#modal-nombre-med", ds.nombre);
  asignarValor(modal, "#modal-concentracion-med", ds.concentracion);
  asignarValor(modal, "#modal-presentacion-med", ds.presentacion);
  asignarValor(modal, "#modal-unidad-med", ds.unidadControl);
  if (ds.idCategoria !== undefined) {
    asignarValor(modal, "#modal-categoria-med", ds.idCategoria || "");
  }
  asignarValor(modal, "#modal-precio-med", ds.precioVenta);
  asignarValor(modal, "#modal-stockMinimo-med", ds.stockMinimo);

  // Clientes
  if (ds.tipoDocumento !== undefined) {
    asignarValor(modal, "#modal-tipoDocumento", ds.tipoDocumento);
    sincronizarToggleDocumento(modal, ds.tipoDocumento);
  }
  if (ds.numeroDocumento !== undefined) {
    const inpDoc = asignarValor(
      modal,
      "#modal-numeroDocumento",
      ds.numeroDocumento,
    );
    const tipo = ds.tipoDocumento || "DNI";
    if (inpDoc) {
      inpDoc.setAttribute("maxlength", tipo === "RUC" ? "11" : "8");
      inpDoc.setAttribute("data-valida", tipo.toLowerCase());
    }
  }
  asignarValor(modal, "#modal-nombreCompleto", ds.nombreCompleto);
  const inpTelCli = asignarValor(modal, "#modal-telefono", ds.telefono);
  if (inpTelCli) inpTelCli.dispatchEvent(new Event("input", { bubbles: true }));
  asignarValor(modal, "#modal-correo", ds.correo);

  // Proveedores
  asignarValor(modal, "#modal-ruc", ds.ruc);
  asignarValor(modal, "#modal-razonSocial", ds.razonSocial);
  const inpTelProv = asignarValor(modal, "#modal-telefono-prov", ds.telefono);
  if (inpTelProv)
    inpTelProv.dispatchEvent(new Event("input", { bubbles: true }));
  asignarValor(modal, "#modal-correo-prov", ds.correo);
  asignarValor(modal, "#modal-direccion", ds.direccion);

  // Usuarios
  asignarValor(modal, "#modal-nombre-user", ds.nombre);
  if (ds.usuario !== undefined) {
    const inpUser = asignarValor(modal, "#modal-nombreUsuario", ds.usuario);
    configurarSoloLectura(inpUser, true);
  }
  asignarValor(modal, "#modal-rol-user", ds.rol);
  const contClave = modal.querySelector("#modal-contenedor-clave");
  const inpClave = modal.querySelector("#modal-clave-user");
  if (contClave) contClave.style.display = "none";
  if (inpClave) {
    inpClave.removeAttribute("required");
    inpClave.value = "";
  }

  // Categorías
  asignarValor(modal, "#modal-nombre-cat", ds.nombre);
  const selPadreCat = modal.querySelector("#modal-padre-cat");
  if (selPadreCat) {
    selPadreCat.querySelectorAll("option").forEach((opt) => {
      opt.disabled = Boolean(ds.id && opt.value === ds.id);
    });
    if (ds.padreId !== undefined) {
      selPadreCat.value = ds.padreId || "";
    }
  }
}

function restaurarModoCrear(modal, form) {
  form.reset();
  configurarSoloLectura(modal.querySelector("#modal-codigo-med"), false);
  asignarValor(modal, "#modal-categoria-med", "");
  asignarValor(modal, "#modal-stockMinimo-med", "5");

  const inpTipoDoc = modal.querySelector("#modal-tipoDocumento");
  if (inpTipoDoc) {
    inpTipoDoc.value = "DNI";
    sincronizarToggleDocumento(modal, "DNI");
    const inpDoc = modal.querySelector("#modal-numeroDocumento");
    if (inpDoc) {
      inpDoc.setAttribute("maxlength", "8");
      inpDoc.setAttribute("data-valida", "dni");
      inpDoc.setAttribute("placeholder", "8 dígitos para DNI");
    }
  }
  const inpTelCli = modal.querySelector("#modal-telefono");
  if (inpTelCli) inpTelCli.setCustomValidity("");

  const inpRucProv = modal.querySelector("#modal-ruc");
  if (inpRucProv) {
    inpRucProv.setAttribute("maxlength", "11");
    inpRucProv.setAttribute("data-valida", "ruc");
  }
  const inpTelProv = modal.querySelector("#modal-telefono-prov");
  if (inpTelProv) inpTelProv.setCustomValidity("");

  configurarSoloLectura(modal.querySelector("#modal-nombreUsuario"), false);
  const contClave = modal.querySelector("#modal-contenedor-clave");
  const inpClave = modal.querySelector("#modal-clave-user");
  if (contClave) contClave.style.display = "";
  if (inpClave) inpClave.setAttribute("required", "true");

  const selPadreCat = modal.querySelector("#modal-padre-cat");
  if (selPadreCat) {
    selPadreCat.querySelectorAll("option").forEach((opt) => {
      opt.disabled = false;
    });
    selPadreCat.value = "";
  }

  asignarValor(modal, "#modal-existencias-motivo", "Existencias iniciales");
  const chkSumar = modal.querySelector(
    "#modal-existencias-confirmarAcumulacion",
  );
  if (chkSumar) chkSumar.checked = false;
}

/**
 * Configura el formulario interno del modal según el modo del disparador.
 * @param {HTMLElement} modal
 * @param {HTMLElement|null} disparador
 */
export function configurarFormularioModal(modal, disparador) {
  const form = modal.querySelector("form");
  if (!form) return;

  const h3Titulo = modal.querySelector(".mh h3");
  if (h3Titulo && !modal.dataset.tituloOriginal) {
    modal.dataset.tituloOriginal = h3Titulo.textContent.trim();
  }
  const btnSubmit = form.querySelector('button[type="submit"]');
  const spanBoton = btnSubmit
    ? btnSubmit.querySelector("span") || btnSubmit
    : null;
  if (spanBoton && !btnSubmit.dataset.textoOriginal) {
    btnSubmit.dataset.textoOriginal = spanBoton.textContent.trim();
  }
  if (!form.dataset.actionOriginal) {
    form.dataset.actionOriginal = form.getAttribute("action") || form.action;
  }

  limpiarErroresModal(modal);
  modal
    .querySelectorAll("#modal-telefono, #modal-telefono-prov")
    .forEach((input) => input.setCustomValidity(""));

  if (modal.id === "modal-clave") {
    const lbl = modal.querySelector("#modal-usuario-nombre");
    const inpNuevaClave = modal.querySelector("#nuevaClave");
    if (disparador?.dataset?.id) {
      form.action = `/usuarios/${disparador.dataset.id}/clave`;
    }
    if (lbl) lbl.textContent = disparador?.dataset?.usuario || "";
    if (inpNuevaClave) inpNuevaClave.value = "";
    return;
  }

  const modo = disparador?.dataset?.modo || "crear";

  if (modo === "editar") {
    if (disparador.dataset.action) form.action = disparador.dataset.action;
    if (h3Titulo && disparador.dataset.titulo)
      h3Titulo.textContent = disparador.dataset.titulo;
    if (spanBoton)
      spanBoton.textContent = disparador.dataset.boton || "Guardar cambios";
    poblarModoEditar(modal, disparador);
  } else if (modo === "subcategoria") {
    form.action =
      disparador.dataset.action || form.dataset.actionOriginal || form.action;
    if (h3Titulo && disparador.dataset.titulo)
      h3Titulo.textContent = disparador.dataset.titulo;
    if (spanBoton)
      spanBoton.textContent = disparador.dataset.boton || "Guardar categoría";
    asignarValor(modal, "#modal-nombre-cat", "");
    const selPadreCat = modal.querySelector("#modal-padre-cat");
    if (selPadreCat) {
      selPadreCat.querySelectorAll("option").forEach((opt) => {
        opt.disabled = false;
      });
      selPadreCat.value = disparador.dataset.padreId || "";
    }
  } else {
    if (form.dataset.actionOriginal) form.action = form.dataset.actionOriginal;
    if (h3Titulo && modal.dataset.tituloOriginal)
      h3Titulo.textContent = modal.dataset.tituloOriginal;
    if (spanBoton && btnSubmit?.dataset.textoOriginal)
      spanBoton.textContent = btnSubmit.dataset.textoOriginal;
    restaurarModoCrear(modal, form);
  }
}
