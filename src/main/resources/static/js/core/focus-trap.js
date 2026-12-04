/**
 * core/focus-trap.js — Utilidades compartidas de accesibilidad y trampa de foco (WCAG 2.1 AA).
 * Botica San Miguel (AyE)
 */

const SELECTOR_ENFOCABLES =
  'button:not([disabled]), [href], input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

/**
 * Determina si un elemento es visible y enfocable en el documento actual.
 * @param {HTMLElement|null} el
 * @returns {boolean}
 */
export function esElementoEnfocable(el) {
  if (!el || typeof el.focus !== "function") return false;
  if (!document.contains(el)) return false;
  if (el.disabled) return false;
  if (el.hasAttribute("hidden") || el.getAttribute("aria-hidden") === "true")
    return false;
  const estilo = window.getComputedStyle
    ? window.getComputedStyle(el)
    : el.style;
  return !(
    estilo &&
    (estilo.display === "none" || estilo.visibility === "hidden")
  );
}

/**
 * Obtiene los elementos enfocables visibles dentro de un contenedor modal o drawer.
 * @param {HTMLElement|null} raiz
 * @returns {HTMLElement[]}
 */
export function obtenerEnfocables(raiz) {
  if (!raiz) return [];
  return Array.from(raiz.querySelectorAll(SELECTOR_ENFOCABLES)).filter((el) => {
    const estilo = window.getComputedStyle
      ? window.getComputedStyle(el)
      : el.style;
    return (
      !estilo || (estilo.display !== "none" && estilo.visibility !== "hidden")
    );
  });
}

/**
 * Mantiene el foco cíclico dentro de `raiz` cuando el usuario pulsa Tab / Shift+Tab.
 * @param {KeyboardEvent} evento
 * @param {HTMLElement|null} raiz
 * @returns {boolean} true si el evento fue interceptado
 */
export function manejarFocusTrap(evento, raiz) {
  if (evento.key !== "Tab" || !raiz) return false;

  const enfocables = obtenerEnfocables(raiz);
  if (enfocables.length === 0) {
    evento.preventDefault();
    return true;
  }

  const primero = enfocables[0];
  const ultimo = enfocables[enfocables.length - 1];

  if (evento.shiftKey) {
    if (
      document.activeElement === primero ||
      !raiz.contains(document.activeElement)
    ) {
      evento.preventDefault();
      ultimo.focus();
      return true;
    }
  } else if (
    document.activeElement === ultimo ||
    !raiz.contains(document.activeElement)
  ) {
    evento.preventDefault();
    primero.focus();
    return true;
  }

  return false;
}

/**
 * Notifica cambios de apertura/cierre de diálogos para sincronizar el drawer móvil.
 */
export function notificarCambioModal() {
  document.dispatchEvent(new CustomEvent("botica:modal-cambio"));
}
