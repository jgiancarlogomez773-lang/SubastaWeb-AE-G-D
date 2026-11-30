// Servicio de subastas. Con VITE_USAR_MOCK distinto de 'false' usa datos simulados;
// con 'false' consume la API real en /api/v1.
import { pedir, ErrorApi } from './api'
import { usarMock } from './auth'
import { construirFormulario } from './formularioSolicitud'

const CATEGORIAS_MOCK = [
  { id: 1, name: 'Accesorios' },
  { id: 2, name: 'Deportes' },
  { id: 3, name: 'Fotografía' },
  { id: 4, name: 'Hogar' },
  { id: 5, name: 'Música' },
]

// Lista simulada en memoria para el modo demo (usuario USER)
const MIS_SUBASTAS_MOCK = [
  {
    id: 101,
    title: 'Cámara analógica Canon AE-1 con lente 50mm',
    description: 'Cámara en excelente estado funcional, incluye estuche original de cuero y correa.',
    categoryId: 3,
    categoryName: 'Fotografía',
    startingPrice: 350000,
    durationHours: 48,
    status: 'ACTIVA',
    reviewRound: 1,
    contentVersion: 1,
    createdAt: '2026-11-27T14:20:00Z',
    startsAt: '2026-11-28T10:00:00Z',
    endsAt: '2026-11-30T10:00:00Z',
  },
  {
    id: 102,
    title: 'Guitarra electroacústica Yamaha',
    description: 'Cuerdas nuevas de acero, sin golpes ni rayones en la caja de resonancia.',
    categoryId: 5,
    categoryName: 'Música',
    startingPrice: 480000,
    durationHours: 72,
    status: 'PENDIENTE_REVISION',
    reviewRound: 1,
    contentVersion: 1,
    createdAt: '2026-11-29T16:10:00Z',
  },
  {
    id: 103,
    title: 'Reloj deportivo resistente al agua',
    description: 'Reloj digital poco uso.',
    categoryId: 1,
    categoryName: 'Accesorios',
    startingPrice: 90000,
    durationHours: 24,
    status: 'RECHAZADA',
    rejectionReason: 'La descripción necesita más detalles sobre el modelo, estado de la batería y accesorios incluidos.',
    reviewRound: 1,
    contentVersion: 1,
    createdAt: '2026-11-26T09:00:00Z',
  },
]

// Bandeja simulada exclusiva para ADMIN (aislada del catálogo público)
const PENDIENTES_ADMIN_MOCK = [
  {
    id: 201,
    title: 'Guitarra acústica',
    description: 'Guitarra acústica de madera laminada en buen estado, incluye funda acolchada y juego de púas.',
    categoryId: 5,
    categoryName: 'Música',
    sellerName: 'Laura G.',
    sellerAlias: '@LauraG',
    startingPrice: 200000,
    durationHours: 72,
    status: 'PENDIENTE_REVISION',
    reviewRound: 2,
    contentVersion: 2,
    createdAt: '2026-11-29T11:30:00Z',
  },
  {
    id: 202,
    title: 'Cámara réflex',
    description: 'Cámara réflex con dos lentes (18-55mm y 50mm), en buen estado. Incluye cargador original y estuche.',
    categoryId: 3,
    categoryName: 'Fotografía',
    sellerName: 'Carlos M.',
    sellerAlias: '@CarlosM',
    startingPrice: 450000,
    durationHours: 48,
    status: 'PENDIENTE_REVISION',
    reviewRound: 1,
    contentVersion: 1,
    createdAt: '2026-11-28T15:45:00Z',
  },
  {
    id: 203,
    title: 'Mesa de comedor',
    description: 'Mesa de comedor en madera maciza para 4 puestos, sin rayones profundos, patas firmes.',
    categoryId: 4,
    categoryName: 'Hogar',
    sellerName: 'Ana P.',
    sellerAlias: '@AnaP',
    startingPrice: 300000,
    durationHours: 24,
    status: 'PENDIENTE_REVISION',
    reviewRound: 1,
    contentVersion: 1,
    createdAt: '2026-11-28T09:15:00Z',
  },
  {
    id: 204,
    title: 'Bicicleta de montaña',
    description: 'Bicicleta rin 29 con frenos de disco hidráulicos y suspensión delantera bloqueable.',
    categoryId: 2,
    categoryName: 'Deportes',
    sellerName: 'Diego R.',
    sellerAlias: '@DiegoR',
    startingPrice: 350000,
    durationHours: 48,
    status: 'PENDIENTE_REVISION',
    reviewRound: 1,
    contentVersion: 1,
    createdAt: '2026-11-27T17:00:00Z',
  },
]

const pausa = (ms = 400) => new Promise((r) => setTimeout(r, ms))

async function categoriasMock() {
  await pausa(150)
  return CATEGORIAS_MOCK
}

async function enviarMock({ title, description, categoryId, startingPrice, durationHours }) {
  await pausa()
  const cat = CATEGORIAS_MOCK.find((c) => c.id === Number(categoryId))
  const nueva = {
    id: Date.now(),
    title: title.trim(),
    description: description.trim(),
    categoryId: Number(categoryId),
    categoryName: cat ? cat.name : 'General',
    sellerName: 'Usuario Demo',
    startingPrice: Number(startingPrice),
    durationHours: Number(durationHours),
    status: 'PENDIENTE_REVISION',
    reviewRound: 1,
    contentVersion: 1,
    createdAt: new Date().toISOString(),
  }
  MIS_SUBASTAS_MOCK.unshift(nueva)
  PENDIENTES_ADMIN_MOCK.unshift({ ...nueva })
  return nueva
}

async function misSolicitudesMock() {
  await pausa(250)
  return [...MIS_SUBASTAS_MOCK]
}

async function editarYReenviarMock(id, datos) {
  await pausa(350)
  const idx = MIS_SUBASTAS_MOCK.findIndex((s) => s.id === Number(id))
  if (idx === -1) {
    throw new ErrorApi(404, { code: 'NOT_FOUND', message: 'La solicitud no existe.' })
  }
  const actual = MIS_SUBASTAS_MOCK[idx]
  if (actual.status !== 'RECHAZADA') {
    throw new ErrorApi(409, { code: 'CONFLICT', message: 'Solo se pueden editar solicitudes rechazadas.' })
  }
  if ((actual.reviewRound || 1) >= 2) {
    throw new ErrorApi(409, { code: 'MAX_ROUNDS', message: 'Ya alcanzaste el límite máximo de 2 rondas de revisión.' })
  }

  const tituloNuevo = datos.title.trim()
  const descNueva = datos.description.trim()
  const catNueva = Number(datos.categoryId)
  const precioNuevo = Number(datos.startingPrice)
  const duracionNueva = Number(datos.durationHours)

  const sinCambios =
    tituloNuevo === actual.title &&
    descNueva === actual.description &&
    catNueva === Number(actual.categoryId) &&
    precioNuevo === Number(actual.startingPrice) &&
    duracionNueva === Number(actual.durationHours) &&
    !datos.image

  if (sinCambios) {
    throw new ErrorApi(409, {
      code: 'NO_CHANGES',
      message: 'Haz al menos un cambio antes de reenviar tu solicitud.',
    })
  }

  const catObj = CATEGORIAS_MOCK.find((c) => c.id === catNueva)
  const actualizada = {
    ...actual,
    title: tituloNuevo,
    description: descNueva,
    categoryId: catNueva,
    categoryName: catObj ? catObj.name : actual.categoryName,
    startingPrice: precioNuevo,
    durationHours: duracionNueva,
    status: 'PENDIENTE_REVISION',
    rejectionReason: null,
    reviewRound: (actual.reviewRound || 1) + 1,
    contentVersion: (actual.contentVersion || 1) + 1,
    createdAt: new Date().toISOString(),
  }
  MIS_SUBASTAS_MOCK[idx] = actualizada
  PENDIENTES_ADMIN_MOCK.unshift({ ...actualizada, sellerName: 'Usuario Demo' })
  return actualizada
}

async function pendientesAdminMock() {
  await pausa(250)
  return PENDIENTES_ADMIN_MOCK.filter((s) => s.status === 'PENDIENTE_REVISION')
}

// GET /categories (público) -> [{ id, name }]
const categoriasReal = () => pedir('GET', '/categories')

// POST /auctions -> 201 { id, title, ..., status: 'PENDIENTE_REVISION' }
const enviarReal = (datos) => pedir('POST', '/auctions', construirFormulario(datos))

// GET /auctions/mine -> 200 [...] (requiere sesión USER)
const misSolicitudesReal = () => pedir('GET', '/auctions/mine')

// PATCH /auctions/{id} + POST /auctions/{id}/resubmit (HU-06)
async function editarYReenviarReal(id, datos) {
  const payload = {
    title: datos.title.trim(),
    description: datos.description.trim(),
    categoryId: Number(datos.categoryId),
    startingPrice: Number(datos.startingPrice),
    durationHours: Number(datos.durationHours),
  }
  await pedir('PATCH', `/auctions/${id}`, payload)
  return pedir('POST', `/auctions/${id}/resubmit`)
}

// GET /admin/auctions/pending -> 200 [...] (requiere sesión ADMIN)
const pendientesAdminReal = () => pedir('GET', '/admin/auctions/pending')

export const obtenerCategorias = usarMock ? categoriasMock : categoriasReal
export const enviarSolicitud = usarMock ? enviarMock : enviarReal
export const obtenerMisSolicitudes = usarMock ? misSolicitudesMock : misSolicitudesReal
export const editarYReenviarSolicitud = usarMock ? editarYReenviarMock : editarYReenviarReal
export const obtenerPendientesAdmin = usarMock ? pendientesAdminMock : pendientesAdminReal