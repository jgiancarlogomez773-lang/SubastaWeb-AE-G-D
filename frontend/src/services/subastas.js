// Servicio de subastas. VITE_USAR_MOCK=true activa la demo simulada.
import { pedir, ErrorApi } from './api'
import { usarMock } from './auth'
import { construirFormulario } from './formularioSolicitud'

const STORAGE_KEY_HISTORIAL_PUJAS = 'subastaweb_historial_pujas_s3'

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
    simularConflicto409: true,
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

const HISTORIAL_MODERACION_MOCK = {
  201: [
    {
      id: 'h-201-1',
      reviewRound: 1,
      decision: 'RECHAZADA',
      reason: 'La foto principal mostraba poca iluminación y faltaba indicar el estado de las cuerdas.',
      moderatorName: 'Moderador Demo',
      decidedAt: '2026-11-28T16:20:00Z',
    },
  ],
  103: [
    {
      id: 'h-103-1',
      reviewRound: 1,
      decision: 'RECHAZADA',
      reason: 'La descripción necesita más detalles sobre el modelo, estado de la batería y accesorios incluidos.',
      moderatorName: 'Moderador Demo',
      decidedAt: '2026-11-26T10:15:00Z',
    },
  ],
}

// Catálogo público simulado (solo ACTIVA y FINALIZADA)
const CATALOGO_PUBLICO_MOCK = [
  {
    id: 101,
    title: 'Cámara analógica Canon AE-1 con lente 50mm',
    description: 'Cámara en excelente estado funcional, incluye estuche original de cuero y correa.',
    categoryId: 3,
    categoryName: 'Fotografía',
    sellerName: 'Usuario Demo',
    startingPrice: 350000,
    currentPrice: 385000,
    bidsCount: 4,
    durationHours: 48,
    status: 'ACTIVA',
    startsAt: '2026-11-28T10:00:00Z',
    endsAt: new Date(Date.now() + 18 * 3600 * 1000).toISOString(),
  },
  {
    id: 301,
    title: 'Teclado mecánico inalámbrico Keychron K2',
    description: 'Switches táctiles, retroiluminación blanca, batería de larga duración y cable USB-C trenzado.',
    categoryId: 1,
    categoryName: 'Accesorios',
    sellerName: 'Mateo V.',
    startingPrice: 220000,
    currentPrice: 250000,
    bidsCount: 3,
    durationHours: 48,
    status: 'ACTIVA',
    startsAt: '2026-11-28T14:00:00Z',
    endsAt: new Date(Date.now() + 29 * 3600 * 1000).toISOString(),
  },
  {
    id: 302,
    title: 'Sintetizador portátil Korg Volca Keys',
    description: 'Sintetizador analógico polifónico de 3 voces con secuenciador loop, ideal para estudio casero.',
    categoryId: 5,
    categoryName: 'Música',
    sellerName: 'Sofía L.',
    startingPrice: 410000,
    currentPrice: 410000,
    bidsCount: 0,
    durationHours: 72,
    status: 'ACTIVA',
    startsAt: '2026-11-29T08:00:00Z',
    endsAt: new Date(Date.now() + 61 * 3600 * 1000).toISOString(),
  },
  {
    id: 303,
    title: 'Lámpara de escritorio articulada estilo industrial',
    description: 'Estructura metálica negro mate con base pesada y bombillo cálido incluido.',
    categoryId: 4,
    categoryName: 'Hogar',
    sellerName: 'Camila T.',
    startingPrice: 85000,
    currentPrice: 115000,
    bidsCount: 5,
    durationHours: 24,
    status: 'ACTIVA',
    startsAt: '2026-11-29T05:00:00Z',
    endsAt: new Date(Date.now() + 7 * 3600 * 1000).toISOString(),
  },
  {
    id: 304,
    title: 'Raqueta de tenis Wilson Blade 98',
    description: 'Grip talla 3, encordado recién cambiado, incluye funda térmica original.',
    categoryId: 2,
    categoryName: 'Deportes',
    sellerName: 'Andrés H.',
    startingPrice: 290000,
    currentPrice: 360000,
    bidsCount: 7,
    durationHours: 48,
    status: 'FINALIZADA',
    startsAt: '2026-11-25T10:00:00Z',
    endsAt: '2026-11-27T10:00:00Z',
  },
  {
    id: 305,
    title: 'Trípode profesional de aluminio Manfrotto',
    description: 'Altura máxima 165 cm, rótula de 3 ejes y zapata rápida.',
    categoryId: 3,
    categoryName: 'Fotografía',
    sellerName: 'Valeria N.',
    startingPrice: 180000,
    currentPrice: 215000,
    bidsCount: 2,
    durationHours: 24,
    status: 'ACTIVA',
    startsAt: '2026-11-29T12:00:00Z',
    endsAt: new Date(Date.now() + 14 * 3600 * 1000).toISOString(),
  },
  {
    id: 306,
    title: 'Cafetera prensa francesa de acero inoxidable 1L',
    description: 'Doble pared térmica, filtro de malla fina de repuesto.',
    categoryId: 4,
    categoryName: 'Hogar',
    sellerName: 'Julián S.',
    startingPrice: 75000,
    currentPrice: 95000,
    bidsCount: 4,
    durationHours: 24,
    status: 'FINALIZADA',
    startsAt: '2026-11-26T09:00:00Z',
    endsAt: '2026-11-27T09:00:00Z',
  },
  {
    id: 307,
    title: 'Set de acuarelas profesionales 24 colores',
    description: 'Estuche metálico completo con pinceles sintéticos de precisión, sin uso.',
    categoryId: 1,
    categoryName: 'Accesorios',
    sellerName: 'Valentina C.',
    startingPrice: 65000,
    currentPrice: 65000,
    bidsCount: 0,
    durationHours: 24,
    status: 'FINALIZADA',
    startsAt: '2026-11-24T08:00:00Z',
    endsAt: '2026-11-25T08:00:00Z',
  },
]

const pausa = (ms = 400) => new Promise((r) => setTimeout(r, ms))

function sincronizarConPujasMock(item) {
  if (!item || typeof window === 'undefined') return item
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY_HISTORIAL_PUJAS)
    if (!raw) return item
    const mapa = JSON.parse(raw)
    const pujas = mapa?.[Number(item.id)]
    if (!Array.isArray(pujas) || pujas.length === 0) return item

    const lider = Number(pujas[0]?.amount ?? item.currentPrice ?? item.startingPrice ?? 0)
    return {
      ...item,
      currentPrice: Math.max(lider, Number(item.currentPrice ?? 0)),
      bidsCount: Math.max(pujas.length, Number(item.bidsCount || 0)),
    }
  } catch {
    return item
  }
}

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
  const tituloNuevo = datos.title.trim()
  const descNueva = datos.description.trim()
  const catNueva = Number(datos.categoryId)
  const precioNuevo = Number(datos.startingPrice)
  const duracionNueva = Number(datos.durationHours)

  const sinCambios =
    !datos.image && tituloNuevo === actual.title &&
    descNueva === actual.description &&
    catNueva === Number(actual.categoryId) &&
    precioNuevo === Number(actual.startingPrice) &&
    duracionNueva === Number(actual.durationHours)

  if (sinCambios) {
    throw new ErrorApi(409, {
      code: 'NO_CHANGES',
      message: 'Haz al menos un cambio antes de reenviar tu solicitud.',
    })
  }

  const catObj = CATEGORIAS_MOCK.find((c) => c.id === catNueva)
  const actualizada = {
    ...actual,
    imageUrl: datos.image ? await new Promise((resolve, reject) => {
      const lector = new FileReader()
      lector.onload = () => resolve(lector.result)
      lector.onerror = () => reject(lector.error)
      lector.readAsDataURL(datos.image)
    }) : actual.imageUrl,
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
  if (actual.rejectionReason) {
    registrarDecisionMock(actual, 'RECHAZADA', actual.rejectionReason)
  }
  MIS_SUBASTAS_MOCK[idx] = actualizada
  for (let i = PENDIENTES_ADMIN_MOCK.length - 1; i >= 0; i--) {
    if (Number(PENDIENTES_ADMIN_MOCK[i].id) === Number(id)) {
      PENDIENTES_ADMIN_MOCK.splice(i, 1)
    }
  }
  PENDIENTES_ADMIN_MOCK.unshift({ ...actualizada, sellerName: 'Usuario Demo' })
  return actualizada
}

async function pendientesAdminMock() {
  await pausa(250)
  return PENDIENTES_ADMIN_MOCK.filter((s) => s.status === 'PENDIENTE_REVISION')
}

function registrarDecisionMock(subasta, decision, reason = null) {
  const id = Number(subasta.id)
  const ronda = Number(subasta.reviewRound || 1)
  const lista = HISTORIAL_MODERACION_MOCK[id] || []

  if (!lista.some(r => Number(r.reviewRound) === ronda)) {
    HISTORIAL_MODERACION_MOCK[id] = [
      ...lista,
      {
        id: `h-${id}-${ronda}`,
        reviewRound: ronda,
        reviewedVersion: Number(subasta.contentVersion || 1),
        decision,
        reason,
        moderatorName: 'Moderador Demo',
        decidedAt: new Date().toISOString(),
      },
    ]
  }
}

async function aprobarAdminMock(id) {
  await pausa(350)
  const idx = PENDIENTES_ADMIN_MOCK.findIndex((s) => s.id === Number(id))
  if (idx === -1) {
    throw new ErrorApi(404, { code: 'NOT_FOUND', message: 'La solicitud no existe.' })
  }
  const actual = PENDIENTES_ADMIN_MOCK[idx]
  if (actual.simularConflicto409 || actual.status !== 'PENDIENTE_REVISION') {
    actual.status = 'ACTIVA'
    throw new ErrorApi(409, {
      code: 'STALE_REVIEW',
      message: `Otro administrador ya decidió la solicitud «${actual.title}». La bandeja se actualizó.`,
    })
  }

  const ahora = new Date()
  const fin = new Date(ahora.getTime() + Number(actual.durationHours || 24) * 3600 * 1000)
  actual.status = 'ACTIVA'
  actual.startsAt = ahora.toISOString()
  actual.endsAt = fin.toISOString()
  registrarDecisionMock(actual, 'APROBADA')

  CATALOGO_PUBLICO_MOCK.unshift({
    ...actual,
    currentPrice: actual.startingPrice,
    bidsCount: 0,
  })

  const idxUser = MIS_SUBASTAS_MOCK.findIndex((s) => s.id === Number(id))
  if (idxUser !== -1) {
    Object.assign(MIS_SUBASTAS_MOCK[idxUser], {
      status: 'ACTIVA',
      startsAt: actual.startsAt,
      endsAt: actual.endsAt,
    })
  }
  return { ...actual }
}

async function rechazarAdminMock(id, reason) {
  await pausa(350)
  const motivo = (reason || '').trim()
  if (motivo.length < 10 || motivo.length > 500) {
    throw new ErrorApi(422, {
      code: 'VALIDATION_ERROR',
      message: 'El motivo debe tener entre 10 y 500 caracteres.',
      details: [{ field: 'reason', message: 'El motivo debe tener entre 10 y 500 caracteres.' }],
    })
  }

  const idx = PENDIENTES_ADMIN_MOCK.findIndex((s) => s.id === Number(id))
  if (idx === -1) {
    throw new ErrorApi(404, { code: 'NOT_FOUND', message: 'La solicitud no existe.' })
  }
  const actual = PENDIENTES_ADMIN_MOCK[idx]
  if (actual.simularConflicto409 || actual.status !== 'PENDIENTE_REVISION') {
    actual.status = 'ACTIVA'
    throw new ErrorApi(409, {
      code: 'STALE_REVIEW',
      message: `Otro administrador ya decidió la solicitud «${actual.title}». La bandeja se actualizó.`,
    })
  }

  actual.status = 'RECHAZADA'
  actual.rejectionReason = motivo
  registrarDecisionMock(actual, 'RECHAZADA', motivo)

  const idxUser = MIS_SUBASTAS_MOCK.findIndex((s) => s.id === Number(id))
  if (idxUser !== -1) {
    Object.assign(MIS_SUBASTAS_MOCK[idxUser], {
      status: 'RECHAZADA',
      rejectionReason: motivo,
    })
  }
  return { ...actual }
}

async function historialModeracionMock(auctionId) {
  await pausa(200)
  const idNum = Number(auctionId)
  const previos = HISTORIAL_MODERACION_MOCK[idNum] || []
  const encontrada =
    PENDIENTES_ADMIN_MOCK.find((s) => s.id === idNum) ||
    MIS_SUBASTAS_MOCK.find((s) => s.id === idNum) ||
    CATALOGO_PUBLICO_MOCK.find((s) => s.id === idNum)

  const lista = [...previos]
  if (encontrada && encontrada.status === 'RECHAZADA' && encontrada.rejectionReason) {
    const yaIncluida = lista.some(
      (r) => Number(r.reviewRound) === Number(encontrada.reviewRound || 1) && r.decision === 'RECHAZADA'
    )
    if (!yaIncluida) {
      lista.push({
        id: `h-${idNum}-${encontrada.reviewRound || 1}`,
        reviewRound: encontrada.reviewRound || 1,
        decision: 'RECHAZADA',
        reason: encontrada.rejectionReason,
        moderatorName: 'Moderador Demo',
        decidedAt: encontrada.createdAt || new Date().toISOString(),
      })
    }
  }

  return lista.sort((a, b) => Number(b.reviewRound || 0) - Number(a.reviewRound || 0))
}

async function catalogoPublicoMock({ page = 1, size = 6, categoryId = '', status = '', q = '' } = {}) {
  await pausa(250)
  // Regla DoD: Visitante ve solo ACTIVA o FINALIZADA, nunca pendientes ni rechazadas
  let visibles = CATALOGO_PUBLICO_MOCK.filter(
    (s) => s.status === 'ACTIVA' || s.status === 'FINALIZADA'
  ).map(sincronizarConPujasMock)

  if (categoryId) {
    visibles = visibles.filter((s) => Number(s.categoryId) === Number(categoryId))
  }
  if (status === 'ACTIVA' || status === 'FINALIZADA') {
    visibles = visibles.filter((s) => s.status === status)
  }

  const texto = (q || '').trim().toLowerCase()
  if (texto) {
    visibles = visibles.filter((s) =>
      (s.title || '').toLowerCase().includes(texto))
  }

  const totalItems = visibles.length
  const totalPages = Math.max(1, Math.ceil(totalItems / size))
  const paginaSegura = Math.min(Math.max(1, Number(page) || 1), totalPages)
  const inicio = (paginaSegura - 1) * size
  const items = visibles.slice(inicio, inicio + size)

  return {
    items,
    page: paginaSegura,
    size,
    totalItems,
    totalPages,
  }
}

const categoriasReal = () => pedir('GET', '/categories')
const enviarReal = (datos) => pedir('POST', '/auctions', construirFormulario(datos))

// Una misma solicitud puede cambiar de imagen mientras la página sigue abierta.
export function imagenDeRevision(item) {
  const url = item.imageUrl
  if (!item.contentVersion || !url?.startsWith('/api/v1/auctions/')) return url
  return url + (url.includes('?') ? '&' : '?') + 'v=' + encodeURIComponent(item.contentVersion)
}

// GET /auctions/mine -> 200 [...] (requiere sesión USER)
const misSolicitudesReal = () => pedir('GET', '/auctions/mine')

async function editarYReenviarReal(id, datos) {
  const payload = {
    title: datos.title.trim(),
    description: datos.description.trim(),
    categoryId: Number(datos.categoryId),
    startingPrice: Number(datos.startingPrice),
    durationHours: Number(datos.durationHours),
  }
  payload.contentVersion = datos.contentVersion
  let cuerpo = payload
  if (datos.image) {
    cuerpo = new FormData()
    cuerpo.append('data', new Blob([JSON.stringify(payload)], { type: 'application/json' }))
    cuerpo.append('image', datos.image)
  }
  const editada = await pedir('PATCH', `/auctions/${id}`, cuerpo)
  try {
    return await reenviarGuardada(id, editada.contentVersion)
  } catch (error) {
    error.guardada = editada
    throw error
  }
}

export function reenviarGuardada(id, version) {
  const query = version == null ? '' : `?contentVersion=${encodeURIComponent(version)}`
  return pedir('POST', `/auctions/${id}/resubmit${query}`)
}

const pendientesAdminReal = () => pedir('GET', '/admin/auctions/pending')

const aprobarAdminReal = (id, contentVersion, reviewRound) =>
  pedir('POST', `/admin/auctions/${id}/review`, {
    decision: 'APROBAR',
    reason: null,
    reviewRound,
    contentVersion,
  })

const rechazarAdminReal = (id, reason, contentVersion, reviewRound) =>
  pedir('POST', `/admin/auctions/${id}/review`, {
    decision: 'RECHAZAR',
    reason: reason.trim(),
    reviewRound,
    contentVersion,
  })

async function historialModeracionReal(auctionId) {
  const resp = await pedir('GET', `/admin/auctions/${encodeURIComponent(auctionId)}/reviews`)
  if (!Array.isArray(resp?.decisions)) {
    throw new Error('Respuesta de historial no valida.')
  }
  return resp.decisions.map((r) => ({
    id: `${auctionId}-${r.reviewRound}`,
    reviewRound: r.reviewRound,
    reviewedVersion: r.reviewedVersion,
    decision: r.decision,
    reason: r.reason,
    moderatorName: r.admin?.fullName,
    decidedAt: r.reviewedAt,
  })).sort((a, b) => Number(b.reviewRound) - Number(a.reviewRound))
}

async function catalogoPublicoReal({ page = 1, size = 6, categoryId = '', status = '', q = '' } = {}) {
  const params = new URLSearchParams()
  params.set('page', String(Math.max(0, Number(page) - 1)))
  params.set('size', String(size))
  if (categoryId) params.set('categoryId', String(categoryId))
  if (status === 'ACTIVA' || status === 'FINALIZADA') params.set('status', status)
  const texto = (q || '').trim()
  if (texto) params.set('q', texto)

  const resp = await pedir('GET', `/auctions?${params.toString()}`)
  const crudos = Array.isArray(resp) ? resp : resp?.items || resp?.content || []
  // Filtro defensivo en frontend para garantizar el DoD: nunca mostrar PENDIENTE_REVISION ni RECHAZADA
  const visibles = crudos.filter((s) => s.status === 'ACTIVA' || s.status === 'FINALIZADA')

  const totalItems = Number(resp?.totalItems ?? resp?.totalElements ?? visibles.length)
  const totalPages = Math.max(1, Number(resp?.totalPages || Math.ceil(totalItems / size) || 1))
  const items = visibles.length > size ? visibles.slice(0, size) : visibles

  return {
    items,
    page: Number(resp?.page ?? (Number(page) - 1)) + 1,
    size: Number(resp?.size || size),
    totalItems,
    totalPages,
  }
}

function sanitizarDetallePublico(item) {
  if (!item || (item.status !== 'ACTIVA' && item.status !== 'FINALIZADA')) {
    throw new ErrorApi(404, {
      code: 'AUCTION_NOT_PUBLIC',
      message: 'La subasta no existe o aún no está disponible al público.',
    })
  }
  // Regla DoD: nunca exponer el correo del vendedor en el detalle público
  const { sellerEmail: _e1, email: _e2, ...limpio } = item
  if (limpio.seller && typeof limpio.seller === 'object') {
    const { email: _e3, ...vendedorLimpio } = limpio.seller
    limpio.seller = vendedorLimpio
  }
  return limpio
}

async function detallePublicoMock(id) {
  await pausa(250)
  const numId = Number(id)
  const encontrada =
    CATALOGO_PUBLICO_MOCK.find((s) => s.id === numId) ||
    MIS_SUBASTAS_MOCK.find((s) => s.id === numId) ||
    PENDIENTES_ADMIN_MOCK.find((s) => s.id === numId)

  return sanitizarDetallePublico(sincronizarConPujasMock(encontrada))
}

async function detallePublicoReal(id) {
  const resp = await pedir('GET', `/auctions/${encodeURIComponent(id)}`)
  return sanitizarDetallePublico(resp)
}

export const obtenerCategorias = usarMock ? categoriasMock : categoriasReal
export const enviarSolicitud = usarMock ? enviarMock : enviarReal
export const obtenerMisSolicitudes = usarMock ? misSolicitudesMock : misSolicitudesReal
export const editarYReenviarSolicitud = usarMock ? editarYReenviarMock : editarYReenviarReal
export const obtenerPendientesAdmin = usarMock ? pendientesAdminMock : pendientesAdminReal
export const aprobarSolicitudAdmin = usarMock ? aprobarAdminMock : aprobarAdminReal
export const rechazarSolicitudAdmin = usarMock ? rechazarAdminMock : rechazarAdminReal
export const obtenerHistorialModeracion = usarMock ? historialModeracionMock : historialModeracionReal
export const obtenerCatalogoPublico = usarMock ? catalogoPublicoMock : catalogoPublicoReal
export const obtenerDetallePublico = usarMock ? detallePublicoMock : detallePublicoReal
/** Consulta administrativa de solo lectura, independiente de la bandeja pendiente. */
export async function consultarHistorialAdminPorId(id) {
  const identificador = String(id).trim()

  if (!/^[1-9]\d{0,18}$/.test(identificador)) {
    throw new ErrorApi(422, {
      code: 'VALIDATION_ERROR',
      message: 'Introduce un identificador de subasta válido.'
    })
  }

  if (usarMock) {
    const subasta = [
      ...PENDIENTES_ADMIN_MOCK,
      ...MIS_SUBASTAS_MOCK,
      ...CATALOGO_PUBLICO_MOCK
    ].find(item => String(item.id) === identificador)

    if (!subasta) {
      throw new ErrorApi(404, {
        code: 'NOT_FOUND',
        message: 'La subasta no existe.'
      })
    }

    return {
      auctionId: subasta.id,
      title: subasta.title,
      status: subasta.status,
      decisiones: await historialModeracionMock(subasta.id)
    }
  }

  const respuesta = await pedir('GET', `/admin/auctions/${encodeURIComponent(identificador)}/reviews`)

  if (!Array.isArray(respuesta?.decisions) ||
      String(respuesta.auctionId) !== identificador) {
    throw new Error('Respuesta de historial inválida.')
  }

  return {
    auctionId: respuesta.auctionId,
    title: respuesta.title,
    status: respuesta.status,
    decisiones: respuesta.decisions.map(r => ({
      reviewRound: r.reviewRound,
      reviewedVersion: r.reviewedVersion,
      decision: r.decision,
      reason: r.reason,
      moderatorName: r.admin?.fullName,
      decidedAt: r.reviewedAt
    })).sort((a, b) => b.reviewRound - a.reviewRound)
  }
}
