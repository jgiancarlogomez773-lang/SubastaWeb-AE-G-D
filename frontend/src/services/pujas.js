// Servicio de pujas (Sprint 3 - T3-03, T3-04, T3-05, T3-06 y Sprint 4 - T4-05).
// La simulación entre pestañas se activa con VITE_USAR_MOCK=true.
import { calcularMinimoPuja, esSubastaPropia, enviarPujaReal, leerPagina, notificarCambioPuja } from './estadoPujas.js'
import { pedir, ErrorApi } from './api'
import { usarMock } from './auth'
import { sesion } from '../stores/sesion'
import { obtenerCatalogoPublico } from './subastas'

const pausa = (ms = 320) => new Promise((r) => setTimeout(r, ms))
const STORAGE_KEY_HISTORIAL = 'subastaweb_historial_pujas_s3'
const STORAGE_KEY_CONFLICTO = 'subastaweb_conflicto_409_s3'

const HISTORIAL_INICIAL = {
  101: [
    { id: 'b-1', amount: 385000, bidderId: 'otro-1', createdAt: new Date(Date.now() - 4 * 60000).toISOString() },
    { id: 'b-2', amount: 375000, bidderId: 'otro-2', createdAt: new Date(Date.now() - 18 * 60000).toISOString() },
    { id: 'b-3', amount: 365000, bidderId: 'otro-1', createdAt: new Date(Date.now() - 45 * 60000).toISOString() },
    { id: 'b-4', amount: 355000, bidderId: 'otro-3', createdAt: new Date(Date.now() - 95 * 60000).toISOString() },
  ],
  301: [
    { id: 'b-11', amount: 250000, bidderId: 'demo-user', bidderEmail: 'demo@subastaweb.co', createdAt: new Date(Date.now() - 9 * 60000).toISOString() },
    { id: 'b-12', amount: 235000, bidderId: 'otro-2', createdAt: new Date(Date.now() - 32 * 60000).toISOString() },
    { id: 'b-13', amount: 225000, bidderId: 'demo-user', bidderEmail: 'demo@subastaweb.co', createdAt: new Date(Date.now() - 70 * 60000).toISOString() },
  ],
  304: [
    { id: 'b-304-1', amount: 360000, bidderId: 'otro-4', createdAt: '2026-11-27T09:50:00Z' },
    { id: 'b-304-2', amount: 345000, bidderId: 'demo-user', bidderEmail: 'demo@subastaweb.co', createdAt: '2026-11-27T09:10:00Z' },
  ],
  305: [
    { id: 'b-21', amount: 215000, bidderId: 'otro-5', createdAt: new Date(Date.now() - 11 * 60000).toISOString() },
    { id: 'b-22', amount: 200000, bidderId: 'otro-6', createdAt: new Date(Date.now() - 40 * 60000).toISOString() },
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

function obtenerMapaHistorialMock() {
  return leerMapaStorage(STORAGE_KEY_HISTORIAL, HISTORIAL_INICIAL)
}

function obtenerMapaConflictoMock() {
  return leerMapaStorage(STORAGE_KEY_CONFLICTO, { 305: true })
}

function normalizarHistorial(items) {
  return items.map(({ amount, createdAt }, i) => ({
    amount,
    placedAt: createdAt,
    alias: 'Postor ' + (items.length - i),
  }))
}

function esPujaDelUsuarioActual(puja, usuario) {
  if (!puja || !usuario) return false
  const userId = usuario.id ?? usuario.userId ?? null
  const userEmail = (usuario.email || usuario.correo || '').trim().toLowerCase()

  if (puja.bidderId != null && userId != null && String(puja.bidderId) === String(userId)) {
    return true
  }
  if (puja.bidderEmail && userEmail && String(puja.bidderEmail).trim().toLowerCase() === userEmail) {
    return true
  }
  if (puja.bidderId === 'demo-user') {
    return true
  }
  return false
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
      code: 'SELF_BID_NOT_ALLOWED',
      message: 'No puedes ofertar en tu propia subasta.',
    })
  }

  const estadoPrevio = await releerLiderMock(key, subasta)
  const minimo = calcularMinimoPuja({
    ...subasta,
    minNextBid: estadoPrevio.minimumBid,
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
      bidderId: 'otro-concurrente',
      createdAt: new Date().toISOString(),
    })
    guardarMapaStorage(STORAGE_KEY_HISTORIAL, mapa)
    notificarCambioPuja(key)

    const nuevoMinimo = ofertaConcurrente + Number(subasta?.minIncrement || 1000)
    throw new ErrorApi(409, {
      code: 'BID_BELOW_MINIMUM',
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
    bidderId: sesion.usuario?.id ?? sesion.usuario?.userId ?? 'demo-user',
    bidderEmail: sesion.usuario?.email ?? 'demo@subastaweb.co',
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

async function obtenerMisOfertasMock() {
  await pausa(240)
  const usuario = sesion.usuario
  if (!usuario) {
    throw new ErrorApi(401, { code: 'UNAUTHORIZED', message: 'Inicia sesión para ver tus ofertas.' })
  }

  const mapa = obtenerMapaHistorialMock()
  const catalogo = await obtenerCatalogoPublico({ page: 1, size: 100 }).catch(() => ({ items: [] }))
  const subastasPorId = new Map((catalogo.items || []).map((s) => [Number(s.id), s]))

  const propias = []
  for (const [idStr, pujas] of Object.entries(mapa)) {
    const auctionId = Number(idStr)
    const lista = Array.isArray(pujas) ? pujas : []
    const ofertaLider = lista[0]
    const subasta = subastasPorId.get(auctionId)

    lista.forEach((puja, index) => {
      if (!esPujaDelUsuarioActual(puja, usuario)) return

      const esLider = index === 0 && Number(puja.amount) === Number(ofertaLider?.amount ?? puja.amount)
      const finalizada =
        subasta?.status === 'FINALIZADA' ||
        (subasta?.endsAt && new Date(subasta.endsAt).getTime() <= Date.now())

      propias.push({
        id: puja.id ?? `mi-puja-${auctionId}-${index}`,
        auctionId,
        auctionTitle: subasta?.title || `Subasta #${auctionId}`,
        categoryName: subasta?.categoryName || 'General',
        auctionStatus: finalizada ? 'FINALIZADA' : 'ACTIVA',
        amount: Number(puja.amount || 0),
        currentPrice: Number(ofertaLider?.amount ?? subasta?.currentPrice ?? puja.amount ?? 0),
        placedAt: puja.createdAt || puja.placedAt || new Date().toISOString(),
        isLeading: esLider,
      })
    })
  }

  return propias.sort((a, b) => new Date(b.placedAt).getTime() - new Date(a.placedAt).getTime())
}

async function obtenerMisOfertasReal() {
  const usuario = sesion.usuario
  if (!usuario) {
    throw new ErrorApi(401, { code: 'UNAUTHORIZED', message: 'Inicia sesión para ver tus ofertas.' })
  }
  const resp = await pedir('GET', '/bids/mine')
  const lista = Array.isArray(resp) ? resp : resp?.items || resp?.content || resp?.bids || []
  const userId = usuario.id ?? usuario.userId ?? null

  return lista
    .filter((item) => {
      if (item.bidderId != null && userId != null) {
        return String(item.bidderId) === String(userId)
      }
      return true
    })
    .map((item, idx) => ({
      id: item.id ?? `bid-${idx}`,
      auctionId: item.auctionId ?? item.auction?.id,
      auctionTitle: item.auctionTitle ?? item.auction?.title ?? `Subasta #${item.auctionId ?? ''}`,
      categoryName: item.categoryName ?? item.auction?.categoryName ?? 'General',
      auctionStatus: item.auctionStatus ?? item.auction?.status ?? 'ACTIVA',
      amount: Number(item.amount || 0),
      currentPrice: Number(item.currentPrice ?? item.auction?.currentPrice ?? item.amount ?? 0),
      placedAt: item.placedAt || item.createdAt || new Date().toISOString(),
      isLeading: Boolean(item.isLeading ?? item.leading ?? Number(item.amount) >= Number(item.currentPrice ?? 0)),
    }))
    .sort((a, b) => new Date(b.placedAt).getTime() - new Date(a.placedAt).getTime())
}

export async function obtenerHistorialOfertas(id, page = 0) {
  if (!usarMock) return leerPagina(id, page)
  const history = normalizarHistorial(obtenerMapaHistorialMock()[Number(id)] || [])
  return { history, bidsCount: history.length, page: 0, totalPages: 1 }
}

export const registrarPuja = usarMock ? enviarPujaMock : enviarPujaReal
export const obtenerMisOfertas = usarMock ? obtenerMisOfertasMock : obtenerMisOfertasReal