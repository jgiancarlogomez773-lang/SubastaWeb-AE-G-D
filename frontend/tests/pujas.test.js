import test from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { ErrorApi, pedir } from '../src/services/api.js'
import {
  calcularMinimoPuja, contador, enviarPujaReal, esSubastaPropia, leerPagina,
  montoCop, notificarCambioPuja, paginaPublica, restante, sincronizarPujas,
  sincronizarReloj, tipoErrorPuja,
} from '../src/services/estadoPujas.js'

const fecha = '2026-12-12T12:00:00.000Z'
const pagina = {
  items: [{ alias: 'Postor 2', amount: 50000, placedAt: fecha, createdAt: 'otra',
    bidderId: 777, email: 'dato privado', bidder: { fullName: 'dato privado' } }],
  totalItems: 25, totalPages: 3, page: 2,
}

test('el total no depende del tamaño de la página y se conserva placedAt', () => {
  assert.deepEqual(paginaPublica(pagina), {
    history: [{ alias: 'Postor 2', amount: 50000, placedAt: fecha }],
    bidsCount: 25, page: 2, totalPages: 3,
  })
})

test('un alias inesperado no publica una identidad', () => {
  const items = [{ ...pagina.items[0], alias: 'correo@example.test' }]
  assert.equal(paginaPublica({ ...pagina, items }).history[0].alias, 'Postor')
})

test('el historial vacío, el inválido y el fallo HTTP son estados distintos', async t => {
  const vacio = { items: [], totalItems: 0, totalPages: 0, page: 0 }
  assert.equal(paginaPublica(vacio).bidsCount, 0)
  assert.throws(() => paginaPublica(null))
  assert.throws(() => paginaPublica({ ...vacio, totalItems: 1 }))
  assert.throws(() => paginaPublica({ ...pagina, items: [{ amount: 50000 }] }))
  t.mock.method(globalThis, 'fetch', async url => {
    assert.equal(url, '/api/v1/auctions/4/bids?page=2&size=12')
    return Response.json({ code: 'INTERNAL_ERROR' }, { status: 500 })
  })
  await assert.rejects(leerPagina(4, 2), { status: 500 })
})

test('el mínimo oficial prevalece aunque la primera oferta iguale el precio inicial', () => {
  const item = { currentPrice: 50000, startingPrice: 50000, minNextBid: 52500 }
  assert.equal(calcularMinimoPuja(item), 52500)
  assert.equal(calcularMinimoPuja({ ...item, minNextBid: 50000 }), 50000)
  assert.equal(calcularMinimoPuja({ ...item, currentPrice: 53000, minNextBid: 55500 }), 55500)
})

test('COP solo acepta enteros positivos de hasta 14 dígitos', () => {
  for (const dato of ['0', '1.5', '50000.1', '5e4', '5,5', '-8', '100000000000000', '']) {
    assert.ok(Number.isNaN(montoCop(dato)))
  }
  assert.equal(montoCop('1.200.000'), 1200000)
  assert.equal(montoCop('99999999999999'), 99999999999999)
})

test('la cuenta usa el servidor y llega a cero independientemente de Date.now', t => {
  t.mock.method(Date, 'now', () => 1)
  const item = sincronizarReloj({ serverTime: fecha, endsAt: '2026-12-12T12:00:02Z' }, 500)
  assert.equal(contador(restante(item, 500)), '00:00:02')
  assert.equal(contador(restante(item, 2400)), '00:00:01')
  assert.equal(contador(restante(item, 2500)), '00:00:00')
  assert.equal(restante(item, 9999), 0)
  assert.equal(restante({ ...item, status: 'FINALIZADA' }, 500), 0)
  assert.equal(restante({ ...item, serverTime: null }, 500), null)
  assert.equal(contador(null), 'Hora no disponible')
})

test('propiedad y errores usan el código de ErrorApi del Sprint 2', () => {
  assert.equal(esSubastaPropia({ sellerId: 1 }, { id: 1 }), true)
  assert.equal(esSubastaPropia({ id: 1 }, { id: 1 }), false)
  for (const [status, code, tipo] of [
    [401, 'AUTH_REQUIRED', 'sesion'], [403, 'SELF_BID_NOT_ALLOWED', 'propia'],
    [403, 'FORBIDDEN', 'permiso'], [409, 'AUCTION_CLOSED', 'cerrada'],
    [409, 'BID_BELOW_MINIMUM', '409'], [404, 'AUCTION_NOT_PUBLIC', 'privada'],
    [422, 'VALIDATION_ERROR', '422'], [500, 'INTERNAL_ERROR', 'red'],
  ]) assert.equal(tipoErrorPuja(new ErrorApi(status, { code })), tipo)
})

test('POST envía solo amount y conserva el recibo sin depender del GET', async t => {
  const cuerpo = { amount: 50000, placedAt: fecha }
  const fetch = t.mock.method(globalThis, 'fetch', async (url, opciones) => {
    if (url === '/api/v1/auth/csrf') {
      assert.equal(opciones.method, 'GET')
      return Response.json({ token: 'prueba' })
    }
    if (opciones.method !== 'GET') assert.equal(opciones.headers['X-CSRF-TOKEN'], 'prueba')
    assert.equal(url, '/api/v1/auctions/3/bids')
    assert.equal(opciones.method, 'POST')
    assert.equal(opciones.credentials, 'same-origin')
    assert.deepEqual(JSON.parse(opciones.body), { amount: 50000 })
    return Response.json(cuerpo, { status: 201 })
  })
  assert.deepEqual(await enviarPujaReal(3, { ...cuerpo, bidderId: 123 }), cuerpo)
  assert.equal(fetch.mock.callCount(), 2)
  assert.equal(fetch.mock.calls.filter(c => c.arguments[1].method === 'POST').length, 1)
})

test('el aviso entre canales comunica la subasta sin datos del comprador', async t => {
  const canal = new BroadcastChannel('subastaweb_canal_pujas_s3')
  t.after(() => canal.close())
  const mensaje = once(canal, 'message', { signal: AbortSignal.timeout(2000) })
  notificarCambioPuja(12)
  const [evento] = await mensaje
  assert.equal(evento.data.auctionId, 12)
  assert.deepEqual(Object.keys(evento.data).sort(), ['auctionId', 'ts'])
})

test('sondeo cada 8 s, pausa oculta, reanudación, storage y limpieza', t => {
  globalThis.document = new EventTarget()
  globalThis.window = new EventTarget()
  t.after(() => { delete globalThis.document; delete globalThis.window })
  let sondear
  window.setInterval = (fn, ms) => { assert.equal(ms, 8000); sondear = fn; return 3 }
  window.clearInterval = id => { assert.equal(id, 3); sondear = null }
  const cambios = []
  const cancelar = sincronizarPujas(id => cambios.push(id))
  sondear()
  document.hidden = true
  sondear()
  document.hidden = false
  document.dispatchEvent(new Event('visibilitychange'))
  const aviso = Object.assign(new Event('storage'), { key: 'subastaweb_canal_pujas_s3', newValue: 'aviso' })
  window.dispatchEvent(aviso)
  cancelar()
  window.dispatchEvent(aviso)
  document.dispatchEvent(new Event('visibilitychange'))
  assert.equal(sondear, null)
  assert.deepEqual(cambios, [null, null, null])
})

test('un 409 conserva el código y la nueva consulta usa el precio vigente', async t => {
  const solicitudes = []
  t.mock.method(globalThis, 'fetch', async (url, opciones) => {
    if (url === '/api/v1/auth/csrf') {
      assert.equal(opciones.method, 'GET')
      return Response.json({ token: 'prueba' })
    }
    if (opciones.method !== 'GET') assert.equal(opciones.headers['X-CSRF-TOKEN'], 'prueba')
    solicitudes.push([opciones.method, url])
    if (opciones.method === 'POST') {
      return Response.json({ code: 'BID_BELOW_MINIMUM' }, { status: 409 })
    }
    return Response.json({ currentPrice: 68000, minNextBid: 70500 })
  })
  await assert.rejects(enviarPujaReal(3, { amount: 60000 }),
    error => error.code === 'BID_BELOW_MINIMUM' && tipoErrorPuja(error) === '409')
  const detalle = await pedir('GET', '/auctions/3')
  assert.equal(calcularMinimoPuja(detalle), 70500)
  assert.deepEqual(solicitudes, [['POST', '/api/v1/auctions/3/bids'], ['GET', '/api/v1/auctions/3']])
})
