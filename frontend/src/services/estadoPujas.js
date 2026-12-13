import { pedir } from './api.js'

const CANAL_PUJAS = 'subastaweb_canal_pujas_s3'
export function notificarCambioPuja(auctionId) {
  try {
    if (typeof BroadcastChannel !== 'undefined') {
      const canal = new BroadcastChannel(CANAL_PUJAS)
      canal.postMessage({ auctionId: Number(auctionId), ts: Date.now() })
      canal.close()
      return
    }
  } catch {
    // Si el canal no está disponible, avisar por storage.
  }
  try {
    window.localStorage.setItem(CANAL_PUJAS, JSON.stringify({ auctionId, ts: Date.now() }))
  } catch {
    // El sondeo sigue activo cuando el navegador bloquea ambos mecanismos.
  }
}

export function suscribirCambiosPuja(callback) {
  const manejadorCanal = (evento) => {
    if (evento?.data?.auctionId != null) {
      callback(Number(evento.data.auctionId))
    }
  }
  const manejadorStorage = (evento) => {
    if (evento.key === CANAL_PUJAS && evento.newValue) {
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


export function sincronizarPujas(actualizar, intervalo = 8000) {
  const visible = (id) => {
    if (!document.hidden) actualizar(id)
  }
  const reanudar = () => visible(null)
  const quitar = suscribirCambiosPuja(visible)
  const timer = window.setInterval(reanudar, intervalo)
  document.addEventListener('visibilitychange', reanudar)
  return () => {
    quitar()
    window.clearInterval(timer)
    document.removeEventListener('visibilitychange', reanudar)
  }
}

// El reloj monotónico mide únicamente el tiempo transcurrido desde la lectura del servidor.
export function sincronizarReloj(detalle, instante = performance.now()) {
  return { ...detalle, referencia: instante }
}

export function horaOficial(item, instante = performance.now()) {
  return Date.parse(item.serverTime) + Math.max(0, instante - item.referencia)
}

export function restante(item, instante = performance.now()) {
  if (item.status === 'FINALIZADA') return 0
  const ms = Date.parse(item.endsAt) - horaOficial(item, instante)
  return Number.isFinite(ms) ? Math.max(0, ms) : null
}

export function contador(ms) {
  if (ms == null) return 'Hora no disponible'
  const s = Math.ceil(ms / 1000)
  return [Math.floor(s / 3600), Math.floor(s / 60) % 60, s % 60]
    .map(n => String(n).padStart(2, '0')).join(':')
}

export function calcularMinimoPuja(subasta) {
  if (!subasta) return 1000
  if (subasta.minNextBid != null) return Number(subasta.minNextBid)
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

export function montoCop(valor) {
  const texto = String(valor).trim()
  if (!/^(?:\d+|\d{1,3}(?:\.\d{3})+)$/.test(texto)) return NaN
  const monto = Number(texto.replaceAll('.', ''))
  return monto > 0 && monto <= 99999999999999 ? monto : NaN
}

export function paginaPublica(datos) {
  if (!Array.isArray(datos?.items) || !Number.isSafeInteger(datos.totalItems)
      || datos.totalItems < datos.items.length || !Number.isInteger(datos.totalPages)
      || !Number.isInteger(datos.page) || (datos.page === 0 && datos.totalItems > 0 && !datos.items.length)) {
    throw new Error('Historial incompleto')
  }
  const history = datos.items.map(({ alias, amount, placedAt }) => {
    if (!Number.isSafeInteger(amount) || !Number.isFinite(Date.parse(placedAt))) {
      throw new Error('Oferta inválida')
    }
    // El contrato de T3-12 solo publica alias ordinales por subasta.
    return { alias: /^Postor \d+$/.test(alias) ? alias : 'Postor', amount, placedAt }
  })
  return { history, bidsCount: datos.totalItems, page: datos.page, totalPages: datos.totalPages }
}

export async function leerPagina(id, page = 0) {
  const ruta = '/auctions/' + encodeURIComponent(id) + '/bids?page=' + page + '&size=12'
  return paginaPublica(await pedir('GET', ruta))
}

export function tipoErrorPuja(e) {
  if (e.status === 401) return 'sesion'
  if (e.status === 404 || e.code === 'AUCTION_NOT_PUBLIC') return 'privada'
  if (e.code === 'SELF_BID_NOT_ALLOWED') return 'propia'
  if (e.status === 403) return 'permiso'
  if (e.code === 'AUCTION_CLOSED') return 'cerrada'
  if (e.code === 'BID_BELOW_MINIMUM' || e.status === 409) return '409'
  if (e.status === 422) return '422'
  return 'red'
}

export async function enviarPujaReal(id, { amount }) {
  // Separar la confirmación del POST de la recarga para no repetir una puja aceptada.
  const recibo = await pedir('POST', '/auctions/' + encodeURIComponent(id) + '/bids', { amount })
  notificarCambioPuja(id)
  return recibo
}
