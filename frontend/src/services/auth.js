// La demo simulada se activa explícitamente con VITE_USAR_MOCK=true.
import { pedir, ErrorApi } from './api'

export const usarMock = import.meta.env.VITE_USAR_MOCK === 'true'

const USUARIOS_MOCK = [
  {
    id: 1,
    fullName: 'Usuario Demo',
    email: 'usuario@example.test',
    password: 'Demo1234',
    role: 'USER',
    status: 'ACTIVO',
    createdAt: '2026-11-15T10:00:00Z',
  },
  {
    id: 2,
    fullName: 'Admin Demo',
    email: 'admin@example.test',
    password: 'Admin1234',
    role: 'ADMIN',
    status: 'ACTIVO',
    createdAt: '2026-11-10T08:30:00Z',
  },
  {
    id: 3,
    fullName: 'Laura Gómez',
    email: 'laura.gomez@example.test',
    password: 'User1234',
    role: 'USER',
    status: 'ACTIVO',
    createdAt: '2026-11-18T14:20:00Z',
  },
  {
    id: 4,
    fullName: 'Carlos Méndez',
    email: 'carlos.mendez@example.test',
    password: 'User1234',
    role: 'USER',
    status: 'ACTIVO',
    createdAt: '2026-11-20T09:45:00Z',
  },
  {
    id: 5,
    fullName: 'Ana Pérez',
    email: 'ana.perez@example.test',
    password: 'User1234',
    role: 'USER',
    status: 'ACTIVO',
    createdAt: '2026-11-22T16:10:00Z',
  },
  {
    id: 6,
    fullName: 'Diego Rodríguez',
    email: 'diego.rodriguez@example.test',
    password: 'User1234',
    role: 'USER',
    status: 'ACTIVO',
    createdAt: '2026-11-25T11:05:00Z',
  },
  {
    id: 7,
    fullName: 'Sofía López',
    email: 'sofia.lopez@example.test',
    password: 'User1234',
    role: 'USER',
    status: 'ACTIVO',
    createdAt: '2026-11-27T17:40:00Z',
  },
]

const CLAVE = 'subastaweb.mock.sesion'

function leerMock() {
  try {
    return JSON.parse(sessionStorage.getItem(CLAVE))
  } catch {
    return null
  }
}

const CLAVE_REGISTRADOS = 'subastaweb.mock.registrados'
function leerRegistrados() {
  try {
    return JSON.parse(sessionStorage.getItem(CLAVE_REGISTRADOS)) || []
  } catch {
    return []
  }
}

// Regla DoD (T4-08): exponer solo datos limitados de usuario y nunca hashes/contraseñas
function sanitizarUsuarioAdmin(usuario) {
  if (!usuario || typeof usuario !== 'object') return null
  return {
    id: usuario.id,
    fullName: usuario.fullName || usuario.name || 'Sin nombre',
    email: usuario.email || '',
    role: usuario.role || 'USER',
    status: usuario.status || (usuario.enabled === false ? 'INACTIVO' : 'ACTIVO'),
    createdAt: usuario.createdAt || null,
  }
}

const pausa = (ms = 300) => new Promise((r) => setTimeout(r, ms))

const real = {
  login: (email, password) => pedir('POST', '/auth/login', { email, password }),
  logout: () => pedir('POST', '/auth/logout'),
  registrar: (datos) => pedir('POST', '/auth/register', datos),
  usuarioActual: async () => {
    try {
      return await pedir('GET', '/auth/me')
    } catch (e) {
      if (e instanceof ErrorApi && e.status === 401) return null
      throw e
    }
  },
  listarUsuariosAdmin: async ({ page = 1, size = 5 } = {}) => {
    const params = new URLSearchParams()
    params.set('page', String(Math.max(0, Number(page) - 1)))
    params.set('size', String(size))

    const resp = await pedir('GET', `/admin/users?${params.toString()}`)
    const crudos = Array.isArray(resp) ? resp : resp?.items || resp?.content || []
    const items = crudos.map(sanitizarUsuarioAdmin).filter(Boolean)
    const totalItems = Number(resp?.totalItems ?? resp?.totalElements ?? items.length)
    const totalPages = Math.max(1, Number(resp?.totalPages || Math.ceil(totalItems / size) || 1))

    return {
      items,
      page: Number(resp?.page ?? Number(page) - 1) + 1,
      size: Number(resp?.size || size),
      totalItems,
      totalPages,
    }
  },
}

const mock = {
  login: async (email, password) => {
    await pausa()
    const u = [...USUARIOS_MOCK, ...leerRegistrados()].find(
      (x) => x.email === email.trim().toLowerCase() && x.password === password
    )
    if (!u) throw new ErrorApi(401, { code: 'AUTH_REQUIRED', message: 'Correo o contraseña incorrectos.' })
    const { password: _omitida, ...publico } = u
    sessionStorage.setItem(CLAVE, JSON.stringify(publico))
    return publico
  },
  logout: async () => {
    await pausa(100)
    sessionStorage.removeItem(CLAVE)
  },
  // Simula POST /auth/register: 201 con el usuario creado (siempre USER) o 409 si el correo existe.
  registrar: async ({ fullName, email, password }) => {
    await pausa()
    const correo = email.trim().toLowerCase()
    const registrados = leerRegistrados()
    const existe = [...USUARIOS_MOCK, ...registrados].some((x) => x.email === correo)
    if (existe) throw new ErrorApi(409, { code: 'EMAIL_ALREADY_EXISTS', message: 'Ya existe una cuenta con ese correo.' })
    const nuevo = {
      id: Date.now(),
      fullName: fullName.trim(),
      email: correo,
      password,
      role: 'USER',
      status: 'ACTIVO',
      createdAt: new Date().toISOString(),
    }
    sessionStorage.setItem(CLAVE_REGISTRADOS, JSON.stringify([...registrados, nuevo]))
    const { password: _omitida, ...publico } = nuevo
    return publico
  },
  usuarioActual: async () => leerMock(),
  listarUsuariosAdmin: async ({ page = 1, size = 5 } = {}) => {
    await pausa(250)
    const actual = leerMock()
    if (!actual || actual.role !== 'ADMIN') {
      throw new ErrorApi(403, { code: 'FORBIDDEN', message: 'No tienes permiso para acceder al listado de usuarios.' })
    }

    const todos = [...USUARIOS_MOCK, ...leerRegistrados()].map(sanitizarUsuarioAdmin)
    const totalItems = todos.length
    const totalPages = Math.max(1, Math.ceil(totalItems / size))
    const paginaSegura = Math.min(Math.max(1, Number(page) || 1), totalPages)
    const inicio = (paginaSegura - 1) * size
    const items = todos.slice(inicio, inicio + size)

    return {
      items,
      page: paginaSegura,
      size,
      totalItems,
      totalPages,
    }
  },
}

const servicio = usarMock ? mock : real
export const iniciarSesion = servicio.login
export const registrarUsuario = servicio.registrar
export const cerrarSesion = servicio.logout
export const obtenerUsuarioActual = servicio.usuarioActual
export const obtenerUsuariosAdmin = servicio.listarUsuariosAdmin