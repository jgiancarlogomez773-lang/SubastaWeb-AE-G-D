// Servicio de subastas. Con VITE_USAR_MOCK distinto de 'false' usa datos simulados;
// con 'false' consume la API real en /api/v1.
import { pedir } from './api'
import { usarMock } from './auth'
import { construirFormulario } from './formularioSolicitud'

const CATEGORIAS_MOCK = [
  { id: 1, name: 'Accesorios' },
  { id: 2, name: 'Deportes' },
  { id: 3, name: 'Fotografía' },
  { id: 4, name: 'Hogar' },
  { id: 5, name: 'Música' },
]

// Lista simulada en memoria para el modo demo (incluye los 3 estados del Sprint 2)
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
    startingPrice: Number(startingPrice),
    durationHours: Number(durationHours),
    status: 'PENDIENTE_REVISION',
    reviewRound: 1,
    contentVersion: 1,
    createdAt: new Date().toISOString(),
  }
  MIS_SUBASTAS_MOCK.unshift(nueva)
  return nueva
}

async function misSolicitudesMock() {
  await pausa(250)
  return [...MIS_SUBASTAS_MOCK]
}

// GET /categories (público) -> [{ id, name }]
const categoriasReal = () => pedir('GET', '/categories')

// POST /auctions -> 201 { id, title, ..., status: 'PENDIENTE_REVISION' }
const enviarReal = (datos) => pedir('POST', '/auctions', construirFormulario(datos))

// GET /auctions/mine -> 200 [...] (requiere sesión USER)
const misSolicitudesReal = () => pedir('GET', '/auctions/mine')

export const obtenerCategorias = usarMock ? categoriasMock : categoriasReal
export const enviarSolicitud = usarMock ? enviarMock : enviarReal
export const obtenerMisSolicitudes = usarMock ? misSolicitudesMock : misSolicitudesReal