document.addEventListener("DOMContentLoaded", () => {
  const mostrarPassword = document.getElementById("mostrar-password");
  const password = document.getElementById("password");
  if (!mostrarPassword || !password) return;

  mostrarPassword.addEventListener("change", () => {
    password.type = mostrarPassword.checked ? "text" : "password";
  });
});
