/**
 * Proyección de saldo en formularios de salida de inventario (cumplimiento CSP).
 */
document.addEventListener("DOMContentLoaded", () => {
  const selectLote = document.getElementById("idLote");
  const inputCantSalida = document.getElementById("cantidad");
  const ayudaStock = document.getElementById("ayuda-stock");
  const saldoRestante = document.getElementById("saldo-restante");
  const cajaSaldo = document.getElementById("caja-saldo");
  const stockElemento = document.getElementById("stock-actual-valor");

  // Vista 1: Salida directa (/salidas/nueva)
  if (selectLote && inputCantSalida && saldoRestante && cajaSaldo) {
    const obtenerStockSeleccionado = () => {
      const opcion = selectLote.options[selectLote.selectedIndex];
      if (!opcion || !opcion.hasAttribute("data-stock")) return 0;
      return Number.parseInt(opcion.getAttribute("data-stock"), 10) || 0;
    };

    const obtenerUnidadSeleccionada = () => {
      const opcion = selectLote.options[selectLote.selectedIndex];
      return (opcion && opcion.getAttribute("data-unidad")) || "";
    };

    const actualizarProyeccion = () => {
      const stockActual = obtenerStockSeleccionado();
      const unidad = obtenerUnidadSeleccionada();

      if (ayudaStock) {
        if (selectLote.value) {
          ayudaStock.textContent = `Stock disponible en lote: ${stockActual} ${unidad}`;
          inputCantSalida.max = stockActual;
        } else {
          ayudaStock.textContent =
            "Selecciona un lote para verificar existencias.";
          inputCantSalida.removeAttribute("max");
        }
      }

      const retiro = Number.parseInt(inputCantSalida.value, 10) || 0;
      const restante = stockActual - retiro;
      saldoRestante.textContent = selectLote.value
        ? `${restante} ${unidad}`
        : "0";

      if (selectLote.value && (restante < 0 || retiro <= 0)) {
        cajaSaldo.style.background = "#fff8f9";
        cajaSaldo.style.borderColor = "#fecdd3";
        saldoRestante.style.color = "#be123c";
      } else if (selectLote.value) {
        cajaSaldo.style.background = "#e9f4f0";
        cajaSaldo.style.borderColor = "#d3ebe3";
        saldoRestante.style.color = "#166a55";
      } else {
        cajaSaldo.style.background = "";
        cajaSaldo.style.borderColor = "";
        saldoRestante.style.color = "";
      }
    };

    selectLote.addEventListener("change", actualizarProyeccion);
    inputCantSalida.addEventListener("input", actualizarProyeccion);
    actualizarProyeccion();
    return;
  }

  // Vista 2: Salida por lote específico (/lotes/{id}/salida)
  if (inputCantSalida && stockElemento && saldoRestante && cajaSaldo) {
    const stockInicial =
      Number.parseInt(stockElemento.getAttribute("data-stock"), 10) || 0;

    const actualizarProyeccionSaldo = () => {
      const retiro = Number.parseInt(inputCantSalida.value, 10) || 0;
      const restante = stockInicial - retiro;
      saldoRestante.textContent = restante;

      if (restante < 0) {
        cajaSaldo.style.background = "#fff8f9";
        cajaSaldo.style.borderColor = "#fecdd3";
        saldoRestante.style.color = "#be123c";
      } else {
        cajaSaldo.style.background = "#e9f4f0";
        cajaSaldo.style.borderColor = "#d3ebe3";
        saldoRestante.style.color = "#166a55";
      }
    };

    inputCantSalida.addEventListener("input", actualizarProyeccionSaldo);
    actualizarProyeccionSaldo();
  }
});
