import assert from 'node:assert/strict'
import { createServer } from 'vite'

const memoria = new Map()
globalThis.localStorage = {
  getItem: k => memoria.get(k) ?? null,
  setItem: (k,v) => memoria.set(k,String(v)),
  removeItem: k => memoria.delete(k),
  clear: () => memoria.clear(),
}

process.env.VITE_USAR_MOCK = 'true'

const servidor = await createServer({
  server: { middlewareMode: true },
  appType: 'custom',
})

try {
  const auth = await servidor.ssrLoadModule('/src/services/auth.js')
  assert.equal(auth.usarMock, true, 'Modo mock obligatorio')

  const s = await servidor.ssrLoadModule('/src/services/subastas.js')
  const propias = await s.obtenerMisSolicitudes()
  assert.ok(Array.isArray(propias), 'Solicitudes simuladas disponibles')

  const rechazada = propias.find(x =>
    x.status === 'RECHAZADA' && x.rejectionReason
  )

  assert.ok(rechazada, 'Fixture rechazada disponible')

  const id = rechazada.id
  const ronda = Number(rechazada.reviewRound || 1)
  const motivo = rechazada.rejectionReason

  const inicial = await s.consultarHistorialAdminPorId(id)

  assert.ok(inicial.decisiones.some(x =>
    Number(x.reviewRound) === ronda && x.reason === motivo
  ))

  console.log('OK: rechazo inicial visible')

  await s.editarYReenviarSolicitud(id, {
    title: rechazada.title + ' - revision',
    description: rechazada.description,
    categoryId: rechazada.categoryId,
    startingPrice: rechazada.startingPrice,
    durationHours: rechazada.durationHours,
  })

  const reenviada = await s.consultarHistorialAdminPorId(id)

  assert.equal(reenviada.status, 'PENDIENTE_REVISION')
  assert.ok(reenviada.decisiones.some(x =>
    Number(x.reviewRound) === ronda && x.reason === motivo
  ))

  console.log('OK: rechazo conservado despues del reenvio')

  await s.aprobarSolicitudAdmin(id)

  const aprobada = await s.consultarHistorialAdminPorId(id)

  assert.equal(aprobada.status, 'ACTIVA')
  assert.equal(Number(aprobada.decisiones[0].reviewRound), ronda + 1)
  assert.equal(aprobada.decisiones[0].decision, 'APROBADA')
  assert.ok(aprobada.decisiones.some(x =>
    Number(x.reviewRound) === ronda && x.reason === motivo
  ))

  console.log('OK: aprobacion y rechazo en orden descendente')

  assert.deepEqual(
    aprobada.decisiones,
    await s.obtenerHistorialModeracion(id)
  )

  console.log('OK: ambas consultas coinciden')

  const repetida = await s.consultarHistorialAdminPorId(id)
  assert.deepEqual(repetida.decisiones, aprobada.decisiones)

  console.log('OK: lectura sin duplicados')

  await assert.rejects(
    () => s.consultarHistorialAdminPorId('0'),
    e => e.status === 422
  )

  await assert.rejects(
    () => s.consultarHistorialAdminPorId('999999999'),
    e => e.status === 404
  )

  console.log('OK: identificador invalido e inexistente')
  console.log('MOCK_DIRIGIDO=6/6')
} finally {
  await servidor.close()
}