/**
 * Lógica interactiva del formulario de orden de compra (cumplimiento CSP).
 */
document.addEventListener("DOMContentLoaded", () => {
  const selectProveedor = document.getElementById("idProveedor");
  const selectMed = document.getElementById("medicamento");
  const inputCantidad = document.getElementById("cantidad");
  const inputCosto = document.getElementById("costo");
  const importePrevio = document.getElementById("importe-previo");
  const resumenProveedor = document.getElementById("resumen-proveedor");
  const resumenMedicamento = document.getElementById("resumen-medicamento");
  const resumenCalculo = document.getElementById("resumen-calculo");
  const observaciones = document.getElementById("observaciones");
  const contadorObservaciones = document.getElementById("observaciones-contador");

  function contarPalabrasConLetras(texto) {
    const tokens = texto.match(/[\p{L}\p{M}\p{N}]+/gu);
    if (!tokens) return 0;
    let cantidad = 0;
    for (const token of tokens) {
      if (/\p{L}/u.test(token)) cantidad++;
    }
    return cantidad;
  }

  function actualizarContadorObservaciones() {
    if (observaciones && contadorObservaciones) {
      contadorObservaciones.textContent = `${contarPalabrasConLetras(observaciones.value)} / 10 palabras`;
      observaciones.setCustomValidity("");
    }
  }

  if (observaciones) {
    observaciones.addEventListener("input", actualizarContadorObservaciones);
    observaciones.form?.addEventListener("submit", (evento) => {
      const cantidadPalabras = contarPalabrasConLetras(observaciones.value);
      if (observaciones.value.trim() && cantidadPalabras < 10) {
        evento.preventDefault();
        observaciones.setCustomValidity("Las observaciones deben describir el pedido con al menos 10 palabras");
        observaciones.reportValidity();
      }
    });
    actualizarContadorObservaciones();
  }

  function actualizarResumenOrden() {
    const cant = Number.parseFloat(inputCantidad?.value) || 0;
    const costo = Number.parseFloat(inputCosto?.value) || 0;
    const total = cant >= 0 && costo >= 0 ? cant * costo : 0;

    if (importePrevio) {
      importePrevio.textContent = `S/ ${total.toFixed(2)}`;
    }
    if (resumenProveedor && selectProveedor) {
      const optProv = selectProveedor.options[selectProveedor.selectedIndex];
      resumenProveedor.textContent = optProv && optProv.value ? optProv.text : "— Sin seleccionar —";
    }
    if (resumenMedicamento && selectMed) {
      const optMed = selectMed.options[selectMed.selectedIndex];
      resumenMedicamento.textContent = optMed && optMed.value ? optMed.text : "— Sin seleccionar —";
    }
    if (resumenCalculo) {
      if (cant > 0 && costo >= 0) {
        resumenCalculo.textContent = `${cant} × S/ ${costo.toFixed(2)}`;
      } else {
        resumenCalculo.textContent = "—";
      }
    }
  }

  selectProveedor?.addEventListener("change", actualizarResumenOrden);
  selectMed?.addEventListener("change", actualizarResumenOrden);
  inputCantidad?.addEventListener("input", actualizarResumenOrden);
  inputCosto?.addEventListener("input", actualizarResumenOrden);
  actualizarResumenOrden();
});
