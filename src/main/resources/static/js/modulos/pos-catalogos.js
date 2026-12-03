/**
 * modulos/pos-catalogos.js — Lectura y caché incremental de catálogos para Caja POS.
 * Botica San Miguel (AyE)
 */

const cacheMedicamentos = new Map();

/**
 * Registra medicamentos obtenidos por búsqueda remota para resolver metadatos en la canasta.
 * @param {Array<Object>} lista
 */
export function registrarMedicamentosPos(lista = []) {
  if (!Array.isArray(lista)) return;
  lista.forEach((med) => {
    if (med && med.idMedicamento != null) {
      cacheMedicamentos.set(Number(med.idMedicamento), med);
    }
  });
}

/**
 * Obtiene el catálogo de medicamentos desde window, caché remota o #select-medicamento.
 * @returns {Array<Object>}
 */
export function obtenerCatalogoMedicamentos() {
  if (Array.isArray(window.CATALOGO_MEDICAMENTOS)) {
    return window.CATALOGO_MEDICAMENTOS;
  }
  const select = document.getElementById("select-medicamento");
  if (select) {
    Array.from(select.options)
      .filter((opt) => opt.value)
      .forEach((opt) => {
        const id = Number(opt.value);
        if (!cacheMedicamentos.has(id)) {
          cacheMedicamentos.set(id, {
            idMedicamento: id,
            codigo: opt.dataset.codigo || "",
            nombre: opt.dataset.nombre || "",
            concentracion: opt.dataset.concentracion || "",
            presentacion: opt.dataset.presentacion || "",
            precioVenta: Number(opt.dataset.precio || 0),
            stockActual: Number(opt.dataset.stock || 0),
            loteFefoSugerido: opt.dataset.loteFefo || "",
          });
        }
      });
  }
  return Array.from(cacheMedicamentos.values());
}

/**
 * Obtiene el catálogo de clientes desde window o #select-cliente.
 * @returns {Array<Object>}
 */
export function obtenerCatalogoClientes() {
  if (Array.isArray(window.CATALOGO_CLIENTES)) {
    return window.CATALOGO_CLIENTES;
  }
  const select = document.getElementById("select-cliente");
  if (!select) return [];
  return Array.from(select.options)
    .filter((opt) => opt.value)
    .map((opt) => ({
      idCliente: Number(opt.value),
      nombreCompleto: opt.dataset.nombre || "",
      tipoDocumento: opt.dataset.tipo || "",
      numeroDocumento: opt.dataset.doc || "",
      numeroCompras: Number(opt.dataset.compras || 0),
      esFrecuente: opt.dataset.frecuente === "true",
    }));
}
