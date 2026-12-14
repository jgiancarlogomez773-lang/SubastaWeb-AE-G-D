// Servicio de pujas (Sprint 3 - T3-03, T3-04, T3-05 y T3-06).
// La simulación entre pestañas se activa con VITE_USAR_MOCK=true.
import { calcularMinimoPuja, esSubastaPropia, enviarPujaReal, leerPagina, notificarCambioPuja } from './estadoPujas.js'
import { ErrorApi } from './api'
import { usarMock } from './auth'
import { sesion } from '../stores/sesion'

const pausa = (ms = 320) => new Promise((r) => setTimeout(r, ms))
const STORAGE_KEY_HISTORIAL = 'subastaweb_historial_pujas_s3'
const STORAGE_KEY_CONFLICTO = 'subastaweb_conflicto_409_s3'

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
  305: [
    { id: 'b-21', amount: 215000, createdAt: new Date(Date.now() - 11 * 60000).toISOString() },
    { id: 'b-22', amount: 200000, createdAt: new Date(Date.now() - 40 * 60000).toISOString() },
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

function obtenerMapaHistorialMock() {
  return leerMapaStorage(STORAGE_KEY_HISTORIAL, HISTORIAL_INICIAL)
}

function obtenerMapaConflictoMock() {
  return leerMapaStorage(STORAGE_KEY_CONFLICTO, { 305: true })
}

function normalizarHistorial(items) {
  return items.map(({ amount, createdAt }, i) => ({
    amount, placedAt: createdAt, alias: 'Postor ' + (items.length - i),
  }))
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


export async function obtenerHistorialOfertas(id, page = 0) {
  if (!usarMock) return leerPagina(id, page)
  const history = normalizarHistorial(obtenerMapaHistorialMock()[Number(id)] || [])
  return { history, bidsCount: history.length, page: 0, totalPages: 1 }
}

export const registrarPuja = usarMock ? enviarPujaMock : enviarPujaReal
