// Validaciones del registro, alineadas con el backend (RegisterRequest) y contratos/sprint-1.md.
export function validarRegistro({ fullName, email, password, confirmacion }) {
  const errores = {}
  const nombre = (fullName || '').trim()
  const correo = (email || '').trim()

  if (!nombre) errores.fullName = 'El nombre completo es obligatorio.'
  else if (nombre.length < 2 || nombre.length > 100) errores.fullName = 'El nombre debe tener entre 2 y 100 caracteres.'

  if (!correo) errores.email = 'El correo es obligatorio.'
  else if (!/^\S+@\S+\.\S+$/.test(correo)) errores.email = 'El formato del correo no es válido.'
  else if (correo.length < 5 || correo.length > 254) errores.email = 'El correo debe tener entre 5 y 254 caracteres.'

  if (!password || !password.trim()) errores.password = 'La contraseña es obligatoria.'
  else if (password.length < 8 || new TextEncoder().encode(password).length > 72) errores.password = 'La contraseña debe tener al menos 8 caracteres y como máximo 72 bytes UTF-8.'

  if (!errores.password && password !== confirmacion) errores.confirmacion = 'Las contraseñas no coinciden.'

  return errores
}

// Convierte details del 422 ([{ field, message }]) en errores por campo del formulario.
export function erroresDeServidor(details) {
  const errores = {}
  for (const d of details || []) {
    if (d && d.field && !errores[d.field]) errores[d.field] = d.message || d.issue
  }
  return errores
}
