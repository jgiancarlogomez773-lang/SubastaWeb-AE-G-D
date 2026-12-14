// Servicio de pujas (Sprint 3 - T3-03, T3-04, T3-05 y T3-06).
// Con VITE_USAR_MOCK distinto de 'false' sincroniza entre pestañas vía localStorage y BroadcastChannel;
// con 'false' consume /api/v1.
import { pedir, ErrorApi } from './api'
import { usarMock } from './auth'
import { sesion } from '../stores/sesion'

const pausa = (ms = 320) => new Promise((r) => setTimeout(r, ms))
const STORAGE_KEY_HISTORIAL = 'subastaweb_historial_pujas_s3'
const STORAGE_KEY_CONFLICTO = 'subastaweb_conflicto_409_s3'
const CANAL_PUJAS = 'subastaweb_canal_pujas_s3'
const TAMANO_PAGINA_HISTORIAL = 20

const HISTORIAL_INICIAL = {
  101: [
    { id: 'b-1', amount: 385000, createdAt: new Date(Date.now() - 4 * 60000).toISOString() },
    { id: 'b-2', amount: 375000, createdAt: new Date(Date.now() - 18 * 60000).toISOString() },
    { id: 'b-3', amount: 365000, createdAt: new Date(Date.now() - 45 * 60000).toISOString() },
    { id: 'b-4', amount: 355000, createdAt: new Date(Date.now() - 95 * 60000).toISOString() },
  ],
  301: [
    { id: 'b-11', amount: 250000, createdAt: new Date(Date.now() - 9 * 60000).toISOString() },
    { id: 'b-12', amount: 235000, createdAt: new Date(Date.now() - 32 * 60000).toISOString() },
    { id: 'b-13', amount: 225000, createdAt: new Date(Date.now() - 70 * 60000).toISOString() },
  ],
  303: [
    { id: 'b-303-1', amount: 115000, createdAt: new Date(Date.now() - 6 * 60000).toISOString() },
    { id: 'b-303-2', amount: 110000, createdAt: new Date(Date.now() - 20 * 60000).toISOString() },
    { id: 'b-303-3', amount: 102000, createdAt: new Date(Date.now() - 45 * 60000).toISOString() },
    { id: 'b-303-4', amount: 95000, createdAt: new Date(Date.now() - 80 * 60000).toISOString() },
    { id: 'b-303-5', amount: 88000, createdAt: new Date(Date.now() - 130 * 60000).toISOString() },
  ],
  304: [
    { id: 'b-304-1', amount: 360000, createdAt: '2026-11-27T09:50:00Z' },
    { id: 'b-304-2', amount: 345000, createdAt: '2026-11-27T09:10:00Z' },
    { id: 'b-304-3', amount: 330000, createdAt: '2026-11-27T08:15:00Z' },
    { id: 'b-304-4', amount: 320000, createdAt: '2026-11-27T06:40:00Z' },
    { id: 'b-304-5', amount: 310000, createdAt: '2026-11-27T04:20:00Z' },
    { id: 'b-304-6', amount: 300000, createdAt: '2026-11-26T22:00:00Z' },
    { id: 'b-304-7', amount: 295000, createdAt: '2026-11-26T18:30:00Z' },
  ],
  305: [
    { id: 'b-21', amount: 215000, createdAt: new Date(Date.now() - 11 * 60000).toISOString() },
    { id: 'b-22', amount: 200000, createdAt: new Date(Date.now() - 40 * 60000).toISOString() },
  ],
  306: [
    { id: 'b-306-1', amount: 95000, createdAt: '2026-11-27T08:45:00Z' },
    { id: 'b-306-2', amount: 90000, createdAt: '2026-11-27T08:05:00Z' },
    { id: 'b-306-3', amount: 85000, createdAt: '2026-11-27T07:20:00Z' },
    { id: 'b-306-4', amount: 80000, createdAt: '2026-11-27T06:10:00Z' },
  ],
}

function clonarRespaldo(respaldo) {
  if (typeof structuredClone === 'function') {
    return structuredClone(respaldo)
  }
  return JSON.parse(JSON.stringify(respaldo))
}

function leerMapaStorage(clave, respaldo) {
  try {
    const raw = window.localStorage.getItem(clave)
    if (!raw) return clonarRespaldo(respaldo)
    return JSON.parse(raw)
  } catch {
    return clonarRespaldo(respaldo)
  }
}

function guardarMapaStorage(clave, valor) {
  try {
    window.localStorage.setItem(clave, JSON.stringify(valor))
  } catch {
    // Ignorar errores de cuota o entorno sin storage
  }
}

export function notificarCambioPuja(auctionId) {
  try {
    if (typeof BroadcastChannel !== 'undefined') {
      const canal = new BroadcastChannel(CANAL_PUJAS)
      canal.postMessage({ auctionId: Number(auctionId), ts: Date.now() })
      canal.close()
    }
  } catch {
    // Ignorar si BroadcastChannel no está disponible
  }
}

export function suscribirCambiosPuja(callback) {
  const manejadorCanal = (evento) => {
    if (evento?.data?.auctionId != null) {
      callback(Number(evento.data.auctionId))
    }
  }
  const manejadorStorage = (evento) => {
    if (evento.key === STORAGE_KEY_HISTORIAL && evento.newValue) {
      callback(null)
    }
  }

  let canal = null
  try {
    if (typeof BroadcastChannel !== 'undefined') {
      canal = new BroadcastChannel(CANAL_PUJAS)
      canal.addEventListener('message', manejadorCanal)
    }
  } catch {
    canal = null
  }

  window.addEventListener('storage', manejadorStorage)

  return () => {
    if (canal) {
      canal.removeEventListener('message', manejadorCanal)
      canal.close()
    }
    window.removeEventListener('storage', manejadorStorage)
  }
}

function obtenerMapaHistorialMock() {
  return leerMapaStorage(STORAGE_KEY_HISTORIAL, HISTORIAL_INICIAL)
}

function obtenerMapaConflictoMock() {
  return leerMapaStorage(STORAGE_KEY_CONFLICTO, { 305: true })
}

export function calcularMinimoPuja(subasta) {
  if (!subasta) return 1000
  const bidsCount = Number(subasta.bidsCount || 0)
  const precioInicial = Number(subasta.startingPrice || 0)
  const ofertaLider = Number(subasta.currentPrice ?? precioInicial)
  const incremento = Number(subasta.minIncrement || 1000)

  if (bidsCount <= 0 && (!subasta.currentPrice || Number(subasta.currentPrice) <= precioInicial)) {
    return Math.max(1000, precioInicial)
  }
  return Math.max(precioInicial, ofertaLider + incremento)
}

export function esSubastaPropia(subasta, usuario) {
  if (!subasta || !usuario) return false
  const userId = usuario.id ?? usuario.userId ?? null
  const sellerId = subasta.sellerId ?? subasta.ownerId ?? subasta.seller?.id ?? null
  if (userId != null && sellerId != null && String(userId) === String(sellerId)) {
    return true
  }
  return Boolean(subasta.isOwnAuction)
}

function sanitizarOfertaPublica(item, index, total) {
  const {
    email: _e1,
    correo: _e2,
    userEmail: _e3,
    bidderEmail: _e4,
    phone: _p1,
    document: _d1,
    userName: _u1,
    fullName: _u2,
    name: _u3,
    bidderName: _u4,
    user: _u5,
    bidder: _u6,
    ...seguro
  } = item || {}

  const numeroPostor = Math.max(1, total - index)
  const aliasAnonimo = seguro.alias || seguro.anonymousAlias || `Postor #${numeroPostor}`
  const fechaIso = seguro.placedAt || seguro.createdAt || seguro.timestamp || new Date().toISOString()

  return {
    id: seguro.id ?? `bid-${index}-${fechaIso}`,
    amount: Number(seguro.amount ?? seguro.offerAmount ?? 0),
    createdAt: fechaIso,
    placedAt: fechaIso,
    alias: aliasAnonimo,
    isLeader: index === 0,
  }
}

function normalizarHistorial(crudo) {
  const lista = Array.isArray(crudo) ? crudo : crudo?.history || crudo?.items || crudo?.bids || []
  const total = lista.length
  return lista.map((item, index) => sanitizarOfertaPublica(item, index, total))
}

function paginarHistorial(crudo, page = 0) {
  const todas = normalizarHistorial(crudo)
  const bidsCount = Number(crudo?.bidsCount ?? crudo?.totalElements ?? todas.length)
  const paginaActual = Math.max(0, Number(page) || 0)

  if (Array.isArray(crudo)) {
    const totalPages = Math.max(1, Math.ceil(todas.length / TAMANO_PAGINA_HISTORIAL))
    const inicio = paginaActual * TAMANO_PAGINA_HISTORIAL
    return {
      history: todas.slice(inicio, inicio + TAMANO_PAGINA_HISTORIAL),
      page: paginaActual,
      totalPages,
      bidsCount,
    }
  }

  return {
    history: todas,
    page: Number(crudo?.page ?? crudo?.number ?? paginaActual),
    totalPages: Math.max(1, Number(crudo?.totalPages ?? Math.ceil(bidsCount / TAMANO_PAGINA_HISTORIAL))),
    bidsCount,
  }
}

async function obtenerHistorialMock(auctionId, page = 0) {
  await pausa(140)
  const mapa = obtenerMapaHistorialMock()
  return paginarHistorial(mapa[Number(auctionId)] || [], page)
}

async function releerLiderMock(auctionId, subastaActual = null) {
  await pausa(150)
  const key = Number(auctionId)
  const mapa = obtenerMapaHistorialMock()
  const historial = normalizarHistorial(mapa[key] || [])
  const lider = historial[0]
  const currentPrice = lider
    ? lider.amount
    : Number(subastaActual?.currentPrice ?? subastaActual?.startingPrice ?? 0)
  const bidsCount = historial.length > 0 ? historial.length : Number(subastaActual?.bidsCount || 0)
  const incremento = Number(subastaActual?.minIncrement || 1000)
  const minimumBid =
    bidsCount === 0 && currentPrice <= Number(subastaActual?.startingPrice || 0)
      ? Math.max(1000, Number(subastaActual?.startingPrice || 0))
      : currentPrice + incremento

  return {
    currentPrice,
    bidsCount,
    minimumBid,
    history: historial,
  }
}

async function enviarPujaMock(auctionId, { amount, subasta }) {
  await pausa(320)
  const key = Number(auctionId)
  const monto = Number(amount)

  if (subasta?.status === 'FINALIZADA' || (subasta?.endsAt && new Date(subasta.endsAt).getTime() <= Date.now())) {
    throw new ErrorApi(409, {
      code: 'AUCTION_CLOSED',
      message: 'Esta subasta ya terminó; no se aceptan más ofertas.',
    })
  }

  if (esSubastaPropia(subasta, sesion.usuario)) {
    throw new ErrorApi(403, {
      code: 'OWN_AUCTION',
      message: 'No puedes ofertar en tu propia subasta.',
    })
  }

  const estadoPrevio = await releerLiderMock(key, subasta)
  const minimo = calcularMinimoPuja({
    ...subasta,
    currentPrice: estadoPrevio.currentPrice,
    bidsCount: estadoPrevio.bidsCount,
  })

  if (!Number.isFinite(monto) || monto < minimo) {
    throw new ErrorApi(422, {
      code: 'BID_TOO_LOW',
      message: `Tu oferta debe ser de al menos $${minimo.toLocaleString('es-CO')} COP.`,
      minimumBid: minimo,
    })
  }

  const conflictos = obtenerMapaConflictoMock()
  if (subasta?.simularConflictoPuja409 || conflictos[key]) {
    conflictos[key] = false
    guardarMapaStorage(STORAGE_KEY_CONFLICTO, conflictos)

    const ofertaConcurrente = Math.max(
      Number(estadoPrevio.currentPrice || subasta?.startingPrice || 0) + 5000,
      monto
    )
    const mapa = obtenerMapaHistorialMock()
    if (!mapa[key]) mapa[key] = []
    mapa[key].unshift({
      id: `b-concurrent-${Date.now()}`,
      amount: ofertaConcurrente,
      createdAt: new Date().toISOString(),
    })
    guardarMapaStorage(STORAGE_KEY_HISTORIAL, mapa)
    notificarCambioPuja(key)

    const nuevoMinimo = ofertaConcurrente + Number(subasta?.minIncrement || 1000)
    throw new ErrorApi(409, {
      code: 'OUTBID_CONFLICT',
      message: `Alguien ofertó antes que tú. El mínimo ahora es $${nuevoMinimo.toLocaleString('es-CO')} COP.`,
      currentPrice: ofertaConcurrente,
      minimumBid: nuevoMinimo,
    })
  }

  const mapa = obtenerMapaHistorialMock()
  if (!mapa[key]) mapa[key] = []
  mapa[key].unshift({
    id: `b-${Date.now()}`,
    amount: monto,
    createdAt: new Date().toISOString(),
  })
  guardarMapaStorage(STORAGE_KEY_HISTORIAL, mapa)
  notificarCambioPuja(key)

  return releerLiderMock(key, {
    ...subasta,
    currentPrice: monto,
    bidsCount: mapa[key].length,
  })
}

async function obtenerHistorialReal(auctionId, page = 0) {
  const resp = await pedir('GET', `/auctions/${encodeURIComponent(auctionId)}/bids?page=${encodeURIComponent(page)}`)
  return paginarHistorial(resp, page)
}

async function releerLiderReal(auctionId, subastaActual = null) {
  const idEnc = encodeURIComponent(auctionId)
  const [detalle, historialResp] = await Promise.all([
    pedir('GET', `/auctions/${idEnc}`),
    pedir('GET', `/auctions/${idEnc}/bids`).catch(() => []),
  ])
  const historial = normalizarHistorial(historialResp)
  const currentPrice = Number(detalle?.currentPrice ?? historial[0]?.amount ?? subastaActual?.startingPrice ?? 0)
  const bidsCount = Number(detalle?.bidsCount ?? historial.length)
  const incremento = Number(detalle?.minIncrement ?? subastaActual?.minIncrement ?? 1000)
  const minimumBid =
    bidsCount === 0 && currentPrice <= Number(detalle?.startingPrice ?? subastaActual?.startingPrice ?? 0)
      ? Math.max(1000, Number(detalle?.startingPrice ?? subastaActual?.startingPrice ?? 0))
      : currentPrice + incremento

  return {
    currentPrice,
    bidsCount,
    minimumBid,
    status: detalle?.status,
    endsAt: detalle?.endsAt,
    history: historial,
  }
}

async function enviarPujaReal(auctionId, { amount, subasta }) {
  await pedir('POST', `/auctions/${encodeURIComponent(auctionId)}/bids`, {
    amount: Number(amount),
  })
  return releerLiderReal(auctionId, subasta)
}

export const obtenerHistorialOfertas = usarMock ? obtenerHistorialMock : obtenerHistorialReal
export const releerLiderSubasta = usarMock ? releerLiderMock : releerLiderReal
export const registrarPuja = usarMock ? enviarPujaMock : enviarPujaReal