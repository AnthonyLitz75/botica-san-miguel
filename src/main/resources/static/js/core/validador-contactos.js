export function validarTelefonoPeruano(valor) {
  const telefono = String(valor || "").trim();
  if (!telefono) {
    return { valido: true, mensaje: "" };
  }
  if (
    !/^\+?[0-9\s().-]+$/.test(telefono) ||
    (telefono.startsWith("+") && !telefono.startsWith("+51"))
  ) {
    return {
      valido: false,
      mensaje:
        "Usa solo dígitos y separadores; el prefijo internacional permitido es +51.",
    };
  }

  let digitos = telefono.replace(/\D/g, "");
  if (
    digitos.startsWith("51") &&
    (digitos.length === 10 || digitos.length === 11)
  ) {
    digitos = digitos.slice(2);
  }
  if (digitos.length < 8 || digitos.length > 9) {
    return {
      valido: false,
      mensaje:
        "El teléfono debe tener 8 o 9 dígitos nacionales; puedes incluir el prefijo +51.",
    };
  }

  return { valido: true, mensaje: "" };
}
