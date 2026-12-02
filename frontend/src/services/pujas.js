// Servicio de pujas (Sprint 3). Con VITE_USAR_MOCK distinto de 'false' simula estados;
// con 'false' consume /api/v1.
import { pedir, ErrorApi } from './api'
import { usarMock } from './auth'
import { sesion } from '../stores/sesion'

const pausa = (ms = 350) => new Promise((r) => setTimeout(r, ms))

// Historial simulado inicial por subasta (solo montos y marcas de tiempo; sin identidad de postores)
const HISTORIAL_MOCK = {
  101: [
    { id: 'b-1', amount: 385000, createdAt: new Date(Date.now() - 4 * 60000).toISOString(), isLeader: true },
    { id: 'b-2', amount: 375000, createdAt: new Date(Date.now() - 18 * 60000).toISOString(), isLeader: false },
    { id: 'b-3', amount: 365000, createdAt: new Date(Date.now() - 45 * 60000).toISOString(), isLeader: false },
    { id: 'b-4', amount: 355000, createdAt: new Date(Date.now() - 95 * 60000).toISOString(), isLeader: false },
  ],
  301: [
    { id: 'b-11', amount: 250000, createdAt: new Date(Date.now() - 9 * 60000).toISOString(), isLeader: true },
    { id: 'b-12', amount: 235000, createdAt: new Date(Date.now() - 32 * 60000).toISOString(), isLeader: false },
    { id: 'b-13', amount: 225000, createdAt: new Date(Date.now() - 70 * 60000).toISOString(), isLeader: false },
  ],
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
  const userNombre = (usuario.fullName || usuario.name || '').trim().toLowerCase()
  const sellerNombre = (subasta.sellerName || subasta.seller?.fullName || '').trim().toLowerCase()
  if (userNombre && sellerNombre && userNombre === sellerNombre && userNombre === 'usuario demo') {
    return Boolean(subasta.isOwnAuction)
  }
  return Boolean(subasta.isOwnAuction)
}

async function obtenerHistorialMock(auctionId) {
  await pausa(150)
  const lista = HISTORIAL_MOCK[Number(auctionId)] || []
  return lista.map((item, index) => ({
    ...item,
    isLeader: index === 0,
  }))
}

async function enviarPujaMock(auctionId, { amount, subasta }) {
  await pausa(350)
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

  // Simulación opcional de conflicto 409 si la subasta está marcada para prueba de concurrencia
  if (subasta?.simularConflictoPuja409) {
    const nuevaLider = Math.max(Number(subasta.currentPrice || subasta.startingPrice || 0) + 5000, monto + 1000)
    throw new ErrorApi(409, {
      code: 'OUTBID_CONFLICT',
      message: `Alguien ofertó antes que tú. El mínimo ahora es ${nuevaLider.toLocaleString('es-CO')} COP.`,
      currentPrice: nuevaLider - 1000,
      minimumBid: nuevaLider,
    })
  }

  const minimo = calcularMinimoPuja(subasta)
  if (!Number.isFinite(monto) || monto < minimo) {
    throw new ErrorApi(422, {
      code: 'BID_TOO_LOW',
      message: `Tu oferta debe ser de al menos ${minimo.toLocaleString('es-CO')} COP.`,
      minimumBid: minimo,
    })
  }

  const key = Number(auctionId)
  if (!HISTORIAL_MOCK[key]) HISTORIAL_MOCK[key] = []
  HISTORIAL_MOCK[key].unshift({
    id: `b-${Date.now()}`,
    amount: monto,
    createdAt: new Date().toISOString(),
    isLeader: true,
  })
  HISTORIAL_MOCK[key] = HISTORIAL_MOCK[key].map((item, idx) => ({
    ...item,
    isLeader: idx === 0,
  }))

  return {
    id: `b-${Date.now()}`,
    amount: monto,
    currentPrice: monto,
    bidsCount: Number(subasta?.bidsCount || 0) + 1,
    minimumBid: monto + Number(subasta?.minIncrement || 1000),
    history: [...HISTORIAL_MOCK[key]],
  }
}

const obtenerHistorialReal = (auctionId) =>
  pedir('GET', `/auctions/${encodeURIComponent(auctionId)}/bids`)

const enviarPujaReal = (auctionId, { amount }) =>
  pedir('POST', `/auctions/${encodeURIComponent(auctionId)}/bids`, { amount: Number(amount) })

export const obtenerHistorialOfertas = usarMock ? obtenerHistorialMock : obtenerHistorialReal
export const registrarPuja = usarMock ? enviarPujaMock : enviarPujaReal