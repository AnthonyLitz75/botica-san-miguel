/**
 * Inicializaciones ligeras de vistas SSR sin scripts inline (cumplimiento CSP).
 */
document.addEventListener("DOMContentLoaded", () => {
  // Categorías: enfocar categoría resaltada
  const categoriaResaltada = document.querySelector(".categoria-resaltada");
  if (categoriaResaltada) {
    categoriaResaltada.scrollIntoView({ behavior: "smooth", block: "nearest" });
  }

  // Clientes: sincronizar tipo de documento en modal
  const selTipoCli = document.getElementById("modal-tipoDocumento");
  const inpNumCli = document.getElementById("modal-numeroDocumento");
  if (selTipoCli && inpNumCli && selTipoCli.tagName === "SELECT") {
    selTipoCli.addEventListener("change", () => {
      if (selTipoCli.value === "RUC") {
        inpNumCli.setAttribute("data-valida", "ruc");
        inpNumCli.setAttribute("placeholder", "11 dígitos para RUC");
      } else {
        inpNumCli.setAttribute("data-valida", "dni");
        inpNumCli.setAttribute("placeholder", "8 dígitos para DNI");
      }
      inpNumCli.dispatchEvent(new Event("input", { bubbles: true }));
    });
  }

  // Lotes: poblar modal de salida de inventario
  document
    .querySelectorAll('[data-modal-open="modal-registrar-salida"]')
    .forEach((btn) => {
      btn.addEventListener("click", () => {
        const idLote = btn.getAttribute("data-lote-id");
        const numLote = btn.getAttribute("data-lote-num");
        const stock = btn.getAttribute("data-stock");
        const form = document.getElementById("form-modal-salida");
        const lblNum = document.getElementById("modal-salida-lote-num");
        const lblStock = document.getElementById("modal-salida-lote-stock");
        const inpCant = document.getElementById("modal-salida-cantidad");
        const maxHelp = document.getElementById("modal-salida-max-help");

        if (form && idLote) {
          form.action = `/lotes/${idLote}/salida`;
        }
        if (lblNum) lblNum.textContent = numLote || "LOTE";
        if (lblStock) lblStock.textContent = `Stock: ${stock || "0"}`;
        if (inpCant && stock) {
          inpCant.max = stock;
          inpCant.value = "1";
        }
        if (maxHelp && stock) {
          maxHelp.textContent = `Puedes retirar hasta ${stock} unidades.`;
        }
      });
    });

  // Comprobante: botón imprimir
  const btnImprimir = document.getElementById("boton-imprimir");
  if (btnImprimir) {
    btnImprimir.addEventListener("click", () => window.print());
  }
});

// Medicamentos: reapertura automática del modal cuando hubo error de validación SSR
window.addEventListener("load", () => {
  const modalMed = document.getElementById("modal-nuevo-medicamento");
  const abrirModal = modalMed?.getAttribute("data-abrir-modal");
  if (abrirModal && window.BoticaModales) {
    window.BoticaModales.abrir("modal-nuevo-medicamento");
  }
});
