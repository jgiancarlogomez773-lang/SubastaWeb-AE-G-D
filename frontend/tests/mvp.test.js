import test from 'node:test'
import assert from 'node:assert/strict'
import { pedir } from '../src/services/api.js'
import { validarImagen } from '../src/services/validacionSolicitud.js'
import { mensajeConflicto } from '../src/services/moderacion.js'

test('token ausente bloquea la escritura antes del PATCH', async t => {
  const fetch = t.mock.method(globalThis, 'fetch', async () => Response.json({}))
  await assert.rejects(pedir('PATCH', '/auctions/1', new FormData()))
  assert.equal(fetch.mock.callCount(), 1)
  assert.equal(fetch.mock.calls[0].arguments[0], '/api/v1/auth/csrf')
})

test('cada operación obtiene su token y nunca repite un POST ante un 403', async t => {
  let lecturas = 0
  const cambios = []
  t.mock.method(globalThis, 'fetch', async (url, opts) => {
    if (opts.method === 'GET') return Response.json({ token: String(++lecturas) })
    cambios.push([opts.method, opts.headers['X-CSRF-TOKEN']])
    return Response.json({}, { status: 403 })
  })
  await assert.rejects(pedir('PATCH', '/auctions/1', new FormData()), { status: 403 })
  await assert.rejects(pedir('POST', '/auctions/1/resubmit'), { status: 403 })
  assert.deepEqual(cambios, [['PATCH', '1'], ['POST', '2']])
})

test('distingue los conflictos de moderación sin atribuir decisiones', () => {
  assert.match(mensajeConflicto('A', 'STALE_REVIEW'), /ronda o versión/)
  assert.match(mensajeConflicto('A', 'MODERATION_CONFLICT'), /ya no está pendiente/)
  assert.doesNotMatch(mensajeConflicto('A', 'CONFLICT'), /administrador|decidió/)
})

test('rechaza archivos vacíos', () => {
  assert.ok(validarImagen({ type: 'image/png', size: 0 }))
})
