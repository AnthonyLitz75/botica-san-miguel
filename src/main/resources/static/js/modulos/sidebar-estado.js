/**
 * sidebar-estado.js — Restaura el estado colapsado de la barra lateral antes del primer pintado.
 */
(function () {
  try {
    if (window.localStorage.getItem("botica.sidebar.colapsada") === "1") {
      document.documentElement.classList.add("sidebar-colapsada");
    }
  } catch (_error) {
    // Si localStorage no está disponible, se conserva el estado expandido por defecto.
  }
})();
