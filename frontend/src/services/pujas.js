// Servicio de pujas (Sprint 3 - T3-03, T3-04 y T3-05).
// Con VITE_USAR_MOCK distinto de 'false' simula estados y concurrencia; con 'false' consume /api/v1.
import { pedir, ErrorApi } from './api'
import { usarMock } from './auth'
import { sesion } from '../stores/sesion'

const pausa = (ms = 320) => new Promise((r) => setTimeout(r, ms))

// Historial simulado en memoria por subasta (solo montos, alias anónimo y marcas de tiempo)
const HISTORIAL_MOCK = {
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
}

const CONFLICTO_PENDIENTE_MOCK = {
  305: true,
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

// Garantiza que nunca se expongan correos, nombres reales ni datos privados en el historial público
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

  return {
    id: seguro.id ?? `bid-${index}-${seguro.createdAt || ''}`,
    amount: Number(seguro.amount ?? seguro.offerAmount ?? 0),
    createdAt: seguro.createdAt || seguro.timestamp || new Date().toISOString(),
    alias: aliasAnonimo,
    isLeader: index === 0,
  }
}

function normalizarHistorial(crudo) {
  const lista = Array.isArray(crudo) ? crudo : crudo?.items || crudo?.bids || []
  const total = lista.length
  return lista.map((item, index) => sanitizarOfertaPublica(item, index, total))
}

async function obtenerHistorialMock(auctionId) {
  await pausa(150)
  return normalizarHistorial(HISTORIAL_MOCK[Number(auctionId)] || [])
}

async function releerLiderMock(auctionId, subastaActual = null) {
  await pausa(160)
  const key = Number(auctionId)
  const historial = normalizarHistorial(HISTORIAL_MOCK[key] || [])
  const lider = historial[0]
  const currentPrice = lider ? lider.amount : Number(subastaActual?.currentPrice ?? subastaActual?.startingPrice ?? 0)
  const bidsCount = Math.max(historial.length, Number(subastaActual?.bidsCount || 0))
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
  await pausa(340)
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

  const minimo = calcularMinimoPuja(subasta)
  if (!Number.isFinite(monto) || monto < minimo) {
    throw new ErrorApi(422, {
      code: 'BID_TOO_LOW',
      message: `Tu oferta debe ser de al menos $${minimo.toLocaleString('es-CO')} COP.`,
      minimumBid: minimo,
    })
  }

  if (subasta?.simularConflictoPuja409 || CONFLICTO_PENDIENTE_MOCK[key]) {
    CONFLICTO_PENDIENTE_MOCK[key] = false
    const ofertaConcurrente = Math.max(
      Number(subasta?.currentPrice || subasta?.startingPrice || 0) + 5000,
      monto
    )
    if (!HISTORIAL_MOCK[key]) HISTORIAL_MOCK[key] = []
    HISTORIAL_MOCK[key].unshift({
      id: `b-concurrent-${Date.now()}`,
      amount: ofertaConcurrente,
      createdAt: new Date().toISOString(),
    })
    const nuevoMinimo = ofertaConcurrente + Number(subasta?.minIncrement || 1000)
    throw new ErrorApi(409, {
      code: 'OUTBID_CONFLICT',
      message: `Alguien ofertó antes que tú. El mínimo ahora es $${nuevoMinimo.toLocaleString('es-CO')} COP.`,
      currentPrice: ofertaConcurrente,
      minimumBid: nuevoMinimo,
    })
  }

  if (!HISTORIAL_MOCK[key]) HISTORIAL_MOCK[key] = []
  HISTORIAL_MOCK[key].unshift({
    id: `b-${Date.now()}`,
    amount: monto,
    createdAt: new Date().toISOString(),
  })

  return releerLiderMock(key, {
    ...subasta,
    currentPrice: monto,
    bidsCount: HISTORIAL_MOCK[key].length,
  })
}

async function obtenerHistorialReal(auctionId) {
  const resp = await pedir('GET', `/auctions/${encodeURIComponent(auctionId)}/bids`)
  return normalizarHistorial(resp)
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