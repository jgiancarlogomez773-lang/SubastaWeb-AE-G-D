import test from 'node:test'
import assert from 'node:assert/strict'
import { setImmediate as esperar } from 'node:timers/promises'
import { build } from 'vite'
import vue from '@vitejs/plugin-vue'
import { createRenderer, h, nextTick, ref } from 'vue'
import { routeLocationKey, routerKey } from 'vue-router'

// Compilar los componentes y sus servicios en memoria, sin servidor ni mocks de la demo.
const entrada = 'virtual:detalle-s3'
const [bundle] = await build({
  configFile: false, envFile: false, logLevel: 'error',
  define: { 'import.meta.env.VITE_USAR_MOCK': '"false"' },
  plugins: [vue(), {
    name: 'detalle-s3', enforce: 'pre',
    resolveId(id) {
      if (id === entrada) return id
      if (id === 'vue' || id === 'vue-router') return { id: import.meta.resolve(id), external: true }
    },
    load(id) {
      if (id === entrada) return `
        export { default as Detalle } from '/src/views/DetalleSubastaView.vue'
        export { default as Resultado } from '/src/views/ResultadoSubasta.vue'
        export { sesion } from '/src/stores/sesion.js'
        export { default as MisSubastas } from '/src/views/MisSubastasView.vue'
        export { default as Bandeja } from '/src/views/BandejaAdminView.vue'
        export { default as Prohibido } from '/src/views/ProhibidoView.vue'
        export { imagenDeRevision, reenviarGuardada } from '/src/services/subastas.js'
      `
    },
  }],
  build: { write: false, minify: false, lib: { entry: entrada, formats: ['es'] },
    rolldownOptions: { input: entrada } },
})
const codigo = bundle.output.find(item => item.type === 'chunk').code
const { Detalle, Resultado, sesion, MisSubastas, Bandeja, Prohibido, imagenDeRevision, reenviarGuardada } =
  await import('data:text/javascript;base64,' + Buffer.from(codigo).toString('base64'))

// Árbol mínimo para el renderizador de Vue. v-model usa el evento input real.
function nodo(tag, texto = '') {
  return Object.assign(new EventTarget(), { tag, texto, props: {}, hijos: [], value: '', getRootNode: () => document })
}
function quitar(el) {
  if (el.padre) el.padre.hijos.splice(el.padre.hijos.indexOf(el), 1)
  el.padre = null
}
const renderer = createRenderer({
  createElement(tag) {
    const el = nodo(tag)
    if (tag === 'select') Object.defineProperty(el, 'options', {
      get: () => el.hijos.filter(h => h.tag === 'option'),
    })
    return el
  },
  createText: texto => nodo('#texto', texto),
  createComment: () => nodo('#comentario'),
  setText(el, texto) { el.texto = texto },
  setElementText(el, texto) { el.texto = texto; el.hijos = [] },
  patchProp(el, clave, _, valor) { el.props[clave] = valor },
  insert(el, padre, antes) {
    quitar(el)
    el.padre = padre
    padre.hijos.splice(antes ? padre.hijos.indexOf(antes) : padre.hijos.length, 0, el)
  },
  remove: quitar,
  parentNode: el => el.padre,
  nextSibling: el => el.padre?.hijos[el.padre.hijos.indexOf(el) + 1],
  setScopeId() {},
})
const recorrer = el => [el, ...el.hijos.flatMap(recorrer)]
const comprador = { id: 2, role: 'USER' }
const vacio = { items: [], totalItems: 0, page: 0, totalPages: 0 }

async function montar(t, usuario = comprador, propias = () => []) {
  const reloj = new Map()
  const canal = new EventTarget()
  const ventana = Object.assign(new EventTarget(), {
    setInterval(fn, ms) { reloj.set(ms, fn); return ms },
    clearInterval(ms) { reloj.delete(ms) },
  })
  const api = {
    propias, consultas: [], envios: [], historial: vacio,
    detalle: {
      id: 3, status: 'ACTIVA', startingPrice: 60000, minNextBid: 60000, currentPrice: 60000,
      serverTime: '2026-12-13T10:00:00Z', endsAt: '2026-12-13T11:00:00Z',
    },
  }
  const anteriores = { window: globalThis.window, document: globalThis.document, Document: globalThis.Document, BroadcastChannel }
  globalThis.window = ventana
  globalThis.Document = class extends EventTarget {}
  globalThis.document = new Document()
  globalThis.BroadcastChannel = class extends EventTarget {
    constructor() { super(); return canal }
  }
  canal.close = canal.postMessage = () => {}
  t.mock.method(globalThis, 'fetch', async (url, opciones) => {
    if (url === '/api/v1/auth/csrf') {
      assert.equal(opciones.method, 'GET')
      return Response.json({ token: 'prueba' })
    }
    if (opciones.method !== 'GET') assert.equal(opciones.headers['X-CSRF-TOKEN'], 'prueba')
    if (url === '/api/v1/auctions/mine') {
      api.consultas.push(opciones)
      return Response.json(await api.propias())
    }
    if (url === '/api/v1/auctions/3/bids' && opciones.method === 'POST') {
      api.envios.push(JSON.parse(opciones.body))
      return api.enviar()
    }
    if (url === '/api/v1/auctions/3/bids?page=0&size=12') {
      return Response.json(api.historial, { status: api.estadoHistorial ?? 200 })
    }
    if (url === '/api/v1/auctions/3') return Response.json(api.detalle, { status: api.estadoDetalle ?? 200 })
    throw Error(url)
  })
  sesion.usuario = usuario
  const raiz = nodo('root')
  const app = renderer.createApp(Detalle)
  app.provide(routeLocationKey, { params: { id: '3' }, fullPath: '/subastas/3' })
  app.provide(routerKey, {})
  app.component('RouterLink', {
    props: ['to'],
    render() { return h('a', { href: this.to.path }, this.$slots.default()) },
  })
  t.after(() => {
    app.unmount()
    Object.assign(globalThis, anteriores)
  })
  app.mount(raiz)
  await esperar()
  const buscar = tag => recorrer(raiz).find(el => el.tag === tag)
  return {
    api, campo: () => buscar('input'), texto: () => recorrer(raiz).map(el => el.texto).join(' '),
    minimo: () => recorrer(recorrer(raiz).find(el => el.props.id === 'minimo-cop')).map(el => el.texto).join(' '),
    boton: () => recorrer(raiz).find(el => el.props.type === 'submit'),
    enviar: () => buscar('form').props.onSubmit(new Event('submit')),
    async escribir(valor) {
      buscar('input').value = valor
      const evento = new Event('input')
      buscar('input').dispatchEvent(evento) // v-model
      buscar('input').props.onInput(evento) // @input en el renderizador de pruebas
      await nextTick()
    },
    async pulsar(texto) {
      recorrer(raiz).find(el => el.tag === 'button' && el.texto.includes(texto)).props.onClick()
      await esperar()
    },
    async sondear() { reloj.get(8000)(); await esperar() },
    async notificar() {
      canal.dispatchEvent(new MessageEvent('message', { data: { auctionId: 3 } }))
      await esperar()
    },
  }
}

test('F-01 vendedor bloqueado desde la carga, sin POST ni datos privados en pantalla', async t => {
  const ui = await montar(t, comprador, () => [{ id: 3, title: 'privado' }])
  assert.equal(ui.api.consultas[0].cache, 'no-store')
  assert.equal(ui.api.consultas[0].credentials, 'same-origin')
  assert.match(ui.texto(), /propia subasta/)
  assert.doesNotMatch(ui.texto(), /privado/)
  assert.ok(ui.campo().props.disabled && ui.boton().props.disabled)
  await ui.enviar()
  assert.equal(ui.api.envios.length, 0)
})

test('F-01 invitado y ADMIN bloqueados sin consultar la lista privada', async t => {
  const ui = await montar(t, null)
  assert.match(ui.texto(), /iniciar sesión/)
  assert.ok(ui.boton().props.disabled)
  sesion.usuario = { role: 'ADMIN' }
  await nextTick()
  assert.match(ui.texto(), /cuentas de comprador/)
  assert.ok(ui.boton().props.disabled)
  assert.equal(ui.api.consultas.length, 0)
})

test('F-01 no habilita mientras espera, descarta otra sesión y permite reintentar', async t => {
  let resolver
  const ui = await montar(t, comprador, () => new Promise(r => { resolver = r }))
  assert.ok(ui.boton().props.disabled)
  ui.api.propias = () => { throw Error('red') }
  sesion.usuario = { role: 'USER', id: 5 }
  await esperar()
  resolver([])
  await esperar()
  assert.match(ui.texto(), /No pudimos comprobar/)
  assert.ok(ui.boton().props.disabled)
  ui.api.propias = () => [{ id: 8 }]
  await ui.pulsar('Reintentar')
  assert.equal(ui.boton().props.disabled, false)
})

for (const origen of ['sondear', 'notificar', '409']) {
  test('F-02 conserva 60000 ante mínimo de 81000 por ' + origen, async t => {
    const ui = await montar(t)
    await ui.escribir('60000')
    Object.assign(ui.api.detalle, { minNextBid: 81000, currentPrice: 80000 })
    if (origen === '409') {
      ui.api.enviar = () => Response.json({ code: 'BID_BELOW_MINIMUM' }, { status: 409 })
      await ui.enviar()
      await esperar()
      assert.ok(ui.texto().includes('El importe ya no alcanza el mínimo vigente. Revisa el precio y el historial antes de volver a ofertar.'))
      assert.doesNotMatch(ui.texto(), /Otra oferta|Oferta registrada/)
    } else await ui[origen]()
    assert.equal(ui.campo().value, '60000')
    assert.match(ui.minimo(), /81\.000 COP/)
    assert.ok(ui.boton().props.disabled)
    assert.match(ui.texto(), /Tu oferta debe ser de al menos .*81\.000 COP\./)
    await ui.enviar()
    await ui.pulsar('Mínimo')
    assert.equal(ui.campo().value, '81000')
    assert.equal(ui.boton().props.disabled, false)
    await ui.pulsar('5.000')
    await ui.pulsar('10.000')
    assert.equal(ui.campo().value, '96000')
    assert.equal(ui.api.envios.length, origen === '409' ? 1 : 0)
  })
}

for (const code of ['AUCTION_CONFLICT', 'AUCTION_CLOSED']) {
  test('EN-12 conserva el tratamiento de HTTP 409 para ' + code, async t => {
    const ui = await montar(t)
    ui.api.enviar = () => Response.json({ code }, { status: 409 })
    await ui.enviar()
    await esperar()
    assert.deepEqual(ui.api.envios, [{ amount: 60000 }])
    assert.doesNotMatch(ui.texto(), /El importe ya no alcanza|Oferta registrada/)
    if (code === 'AUCTION_CLOSED') {
      assert.match(ui.texto(), /El plazo terminó. No se aceptan más ofertas/)
      assert.doesNotMatch(ui.texto(), /Subasta finalizada/)
      assert.ok(ui.boton().props.disabled)
    } else {
      assert.ok(ui.texto().includes('No se pudo registrar la oferta. Revisa el mínimo actualizado.'))
    }
  })
}

test('HU-14 separa plazo vigente, vencimiento y cierre persistido', async t => {
  const ui = await montar(t)
  assert.match(ui.texto(), /Activa/)
  assert.equal(ui.boton().props.disabled, false)
  ui.api.detalle.serverTime = ui.api.detalle.endsAt
  await ui.sondear()
  assert.match(ui.texto(), /Cierre pendiente/)
  assert.match(ui.texto(), /Comprobar resultado/)
  assert.doesNotMatch(ui.texto(), /finalizada|terminó sin ofertas|Ganador/i)
  assert.ok(ui.boton().props.disabled)
  await ui.enviar()
  assert.equal(ui.api.envios.length, 0)
  ui.api.detalle.status = 'FINALIZADA'
  await ui.sondear()
  assert.match(ui.texto(), /Esta subasta terminó sin ofertas/)
  assert.match(ui.texto(), /Ver resultado de la subasta/)
  assert.ok(ui.boton().props.disabled)
})

function montarResultado(t, inicial = 1) {
  const id = ref(inicial)
  const consultas = []
  t.mock.method(globalThis, 'fetch', url => new Promise((resolve, reject) => {
    const actual = id.value
    consultas.push({
      url, reject,
      responder(status = 200) {
        resolve(Response.json({ titulo: 'Lote ' + actual, ganador: null }, { status }))
      },
    })
  }))
  const raiz = nodo('root')
  const app = renderer.createApp({ render: () => h(Resultado, { id: id.value }) })
  app.provide(routerKey, {})
  app.mount(raiz)
  t.after(() => app.unmount())
  return {
    consultas,
    texto: () => recorrer(raiz).map(el => el.texto).join(' '),
    async navegar(destino) { id.value = destino; await nextTick() },
    pulsar(label) {
      recorrer(raiz).find(el => el.tag === 'button' && el.texto.includes(label)).props.onClick()
    },
  }
}

for (const [origen, destino, fallo] of [[1, 2, false], [2, 1, false], [1, 2, true]]) {
  test(`HU-14 ${origen} → ${destino} descarta ${fallo ? 'error' : 'resultado'} tardío`, async t => {
    const ui = montarResultado(t, origen)
    await ui.navegar(destino)
    const [primera, segunda] = ui.consultas
    assert.equal(segunda.url, '/api/v1/auctions/' + destino + '/result')
    segunda.responder()
    await esperar()
    const visible = ui.texto()
    assert.ok(visible.includes('Lote ' + destino))
    if (fallo) primera.reject(Error('fallo anterior'))
    else primera.responder()
    await esperar()
    assert.equal(ui.texto(), visible)
  })
}

test('HU-14 el reintento obsoleto no retira la carga ni muestra el lote anterior', async t => {
  const ui = montarResultado(t)
  ui.consultas[0].responder(500)
  await esperar()
  ui.pulsar('Reintentar')
  await ui.navegar(2)
  ui.consultas[1].responder()
  await esperar()
  assert.match(ui.texto(), /Cargando resultado/)
  assert.doesNotMatch(ui.texto(), /Lote 1|Reintentar/)
  ui.consultas[2].responder()
  await esperar()
  assert.match(ui.texto(), /Lote 2/)
  await ui.navegar(3)
  assert.doesNotMatch(ui.texto(), /Lote 2|Sin ofertas/)
})

test('HU-14 el 409 permite comprobar manualmente el cierre sin anticipar el resultado', async t => {
  const ui = montarResultado(t)
  ui.consultas[0].responder(409)
  await esperar()
  assert.doesNotMatch(ui.texto(), /Ir a la puja|Finalizada|Sin ofertas|Ganador/)
  assert.match(ui.texto(), /falta confirmar el cierre/)
  assert.equal(ui.consultas.length, 1)
  ui.pulsar('Comprobar resultado')
  ui.consultas[1].responder()
  await esperar()
  assert.match(ui.texto(), /Sin ofertas/)
})

for (const fallo of ['ninguno', 'detalle', 'historial']) {
  test('T4-04 recibo 201 sin error visual ni ARIA y sin reenvío, fallo GET: ' + fallo, async t => {
    const ui = await montar(t)
    ui.api.enviar = () => {
      Object.assign(ui.api.detalle, { currentPrice: 60000, minNextBid: 61000 })
      if (fallo === 'detalle') ui.api.estadoDetalle = 503
      if (fallo === 'historial') ui.api.estadoHistorial = 503
      return Response.json({ amount: 60000 }, { status: 201 })
    }
    await ui.enviar()
    await esperar()
    assert.match(ui.texto(), /Oferta registrada por .*60\.000/)
    assert.doesNotMatch(ui.texto(), /Tu oferta debe|Ya registraste|No pudimos confirmar si/)
    if (fallo !== 'detalle') assert.match(ui.minimo(), /61\.000/)
    if (fallo === 'detalle') assert.match(ui.texto(), /No pudimos actualizar el precio/)
    if (fallo === 'historial') assert.match(ui.texto(), /No pudimos actualizar el historial/)
    assert.equal(ui.campo().props['aria-invalid'], false)
    assert.equal(ui.campo().props['aria-describedby'], 'minimo-cop')
    assert.ok(ui.boton().props.disabled)
    await ui.enviar()
    assert.deepEqual(ui.api.envios, [{ amount: 60000 }])
  })
}

test('T4-04 conserva la edición posterior y señala errores de la nueva oferta', async t => {
  const ui = await montar(t)
  ui.api.enviar = () => Response.json({ amount: 60000 }, { status: 201 })
  await ui.enviar()
  await esperar()
  await ui.escribir('68000')
  assert.equal(ui.boton().props.disabled, false)
  Object.assign(ui.api.detalle, { currentPrice: 70000, minNextBid: 71000 })
  await ui.notificar()
  assert.equal(ui.campo().value, '68000')
  assert.match(ui.texto(), /Tu oferta debe ser de al menos .*71\.000/)
  await ui.escribir('60000')
  assert.equal(ui.campo().props['aria-invalid'], true)
  assert.equal(ui.campo().props['aria-describedby'], 'minimo-cop error-cop')
  assert.ok(ui.boton().props.disabled)
  await ui.escribir('71000')
  assert.equal(ui.campo().props['aria-invalid'], false)
  assert.equal(ui.boton().props.disabled, false)
  assert.equal(ui.api.envios.length, 1)
})

test('F-02 conserva el recibo tras un 503 y evita repetir la puja ante una lectura atrasada', async t => {
  const ui = await montar(t)
  ui.api.enviar = () => {
    ui.api.estadoDetalle = 503
    return Response.json({ amount: 60000 }, { status: 201 })
  }
  await ui.enviar()
  await esperar()
  assert.match(ui.texto(), /Oferta registrada/)
  assert.match(ui.texto(), /No pudimos actualizar el precio/)
  ui.api.estadoDetalle = 200
  await ui.sondear()
  assert.ok(ui.boton().props.disabled)
  await ui.enviar()
  assert.equal(ui.api.envios.length, 1)
  Object.assign(ui.api.detalle, { currentPrice: 60000, minNextBid: 61000 })
  await ui.sondear()
  assert.equal(ui.campo().value, '60000')
  assert.match(ui.texto(), /Oferta registrada/)
  assert.ok(ui.boton().props.disabled)
})

test('F-02 una respuesta de red perdida no afirma que la puja falló y actualiza antes de reintentar', async t => {
  const ui = await montar(t)
  ui.api.enviar = () => {
    Object.assign(ui.api.detalle, { minNextBid: 61000, currentPrice: 60000, bidsCount: 1 })
    ui.api.historial = {
      items: [{ alias: 'Postor 1', amount: 60000, placedAt: '2026-12-13T10:01:00Z' }],
      totalItems: 1, page: 0, totalPages: 1,
    }
    throw new TypeError('Failed to fetch')
  }

  await ui.enviar()
  await esperar()

  assert.match(ui.texto(), /No pudimos confirmar si tu oferta se registró\. Actualiza la subasta antes de volver a intentarlo\./)
  assert.match(ui.texto(), /61\.000/)
  assert.ok(ui.boton().props.disabled)
  assert.deepEqual(ui.api.envios, [{ amount: 60000 }])
})

test('F-02 un solo POST y recibo visible aunque el detalle deje de estar disponible', async t => {
  const ui = await montar(t)
  ui.api.enviar = () => {
    ui.api.estadoDetalle = 404
    return Response.json({ amount: 60000 }, { status: 201 })
  }
  await Promise.all([ui.enviar(), ui.enviar()])
  await esperar()
  assert.deepEqual(ui.api.envios, [{ amount: 60000 }])
  assert.match(ui.texto(), /Oferta registrada/)
  assert.match(ui.texto(), /Subasta no disponible/)
  assert.equal(ui.boton(), undefined)
  sesion.usuario = null
  await nextTick()
  assert.doesNotMatch(ui.texto(), /Oferta registrada/)
})

test('F-04 distingue historial vacío, consulta fallida y cierre sin ofertas', async t => {
  const ui = await montar(t)
  assert.match(ui.texto(), /Aún no hay ofertas/)
  ui.api.historial = null
  await ui.sondear()
  assert.match(ui.texto(), /No pudimos actualizar el historial/)
  assert.doesNotMatch(ui.texto(), /Aún no hay ofertas|terminó sin ofertas/)
  ui.api.historial = vacio
  ui.api.detalle.status = 'FINALIZADA'
  await ui.sondear()
  assert.match(ui.texto(), /Esta subasta terminó sin ofertas/)
  assert.doesNotMatch(ui.texto(), /Aún no hay ofertas/)
  assert.ok(ui.boton().props.disabled)
})

test('F-05 bloquea importes inválidos también al enviar con teclado y explica el error', async t => {
  const ui = await montar(t)
  for (const valor of ['', 'abc', '-1', '60000,1', '59999']) {
    await ui.escribir(valor)
    assert.ok(ui.boton().props.disabled)
    assert.equal(ui.campo().props.disabled, false)
    assert.match(ui.campo().props['aria-describedby'], /error-cop/)
    assert.match(ui.texto(), /monto válido|Tu oferta debe ser de al menos/)
    await ui.enviar()
  }
  assert.equal(ui.api.envios.length, 0)
  await ui.escribir('60.000')
  assert.equal(ui.boton().props.disabled, false)
})

test('FL04 omite el parámetro si no se proporciona versión', async t => {
  const envios = []
  t.mock.method(globalThis, 'fetch', async (url, opciones) => {
    if (opciones.method === 'GET') return Response.json({ token: 'prueba' })
    envios.push(url)
    return Response.json({})
  })
  await reenviarGuardada(17)
  assert.deepEqual(envios, ['/api/v1/auctions/17/resubmit'])
})

for (const [vista, carga, permiso, error] of [
  [MisSubastas, 'Cargando tus subastas…', 'No tienes permiso para ver esta página.',
    'No pudimos cargar tus subastas. Revisa tu conexión e inténtalo de nuevo.'],
  [Bandeja, 'Cargando solicitudes…', 'Esta sección es solo para administradores.',
    'No pudimos cargar la bandeja. Revisa tu conexión e inténtalo de nuevo.'],
]) {
  for (const status of [403, 503]) {
    test('S2-F08 ' + carga + ' HTTP ' + status, async t => {
      const anterior = sesion.usuario
      sesion.usuario = vista === Bandeja
        ? { id: 1, role: 'ADMIN' }
        : { id: 2, role: 'USER' }
      t.after(() => { sesion.usuario = anterior })
      t.mock.method(globalThis, 'fetch', async url => url.endsWith('/categories')
        ? Response.json([]) : Response.json({}, { status }))
      const root = nodo('root')
      const app = renderer.createApp(vista)
      app.provide(routerKey, {})
      app.component('RouterLink', { props: ['to'], render() { return this.$slots.default() } })
      app.mount(root)
      t.after(() => app.unmount())
      const texto = () => recorrer(root).map(el => el.texto).join(' ')
      assert.ok(texto().includes(carga))
      await esperar()
      assert.ok(texto().includes(status === 403 ? permiso : error))
    })
  }
}

test('S2-F08 reserva el mensaje ADMIN para el acceso a la bandeja', () => {
  for (const query of [{}, { seccion: 'admin' }]) {
    const root = nodo('root')
    const app = renderer.createApp(Prohibido)
    app.config.globalProperties.$route = { query }
    app.component('RouterLink', { props: ['to'], render() { return this.$slots.default() } })
    app.mount(root)
    const texto = recorrer(root).map(el => el.texto).join(' ')
    assert.ok(texto.includes('No tienes permiso para ver esta página.'))
    assert.equal(texto.includes('Esta sección es solo para administradores.'), query.seccion === 'admin')
    app.unmount()
  }
})

test('FL04 imagenDeRevision distingue versiones y conserva parámetros de la URL', () => {
  const imageUrl = '/api/v1/auctions/17/image'
  assert.equal(imagenDeRevision({ imageUrl, contentVersion: 2 }), imageUrl + '?v=2')
  assert.equal(imagenDeRevision({ imageUrl: imageUrl + '?size=sm', contentVersion: 3 }), imageUrl + '?size=sm&v=3')
})

test('FL04 imagenDeRevision conserva URL sin versión e imagen ausente', () => {
  const imageUrl = '/api/v1/auctions/17/image'
  assert.equal(imagenDeRevision({ imageUrl }), imageUrl)
  assert.equal(imagenDeRevision({ imageUrl, contentVersion: null }), imageUrl)
  assert.equal(imagenDeRevision({ imageUrl: null, contentVersion: 2 }), null)
  assert.equal(imagenDeRevision({ contentVersion: 2 }), undefined)
})

test('FL04 imagenDeRevision conserva imágenes mock y externas', () => {
  for (const imageUrl of ['data:image/png;base64,AA==', 'blob:demo', '/mock/mesa.png', 'https://example.test/a.jpg']) {
    assert.equal(imagenDeRevision({ imageUrl, contentVersion: 4 }), imageUrl)
  }
})

for (const canResubmit of [true, false, undefined]) {
  test('FL04 recupera una solicitud sin editar tras recarga con canResubmit=' + canResubmit, async t => {
    const item = {
      id: 17, title: 'Mesa de madera', description: 'Mesa para cuatro personas en buen estado.',
      categoryId: 1, startingPrice: 60000, durationHours: 24, imageUrl: '/api/v1/auctions/17/image',
      status: 'RECHAZADA', contentVersion: 3, reviewRound: 1, canResubmit,
      createdAt: '2026-12-13T12:00:00Z', rejectionReason: 'Actualizar la imagen.',
    }
    const escrituras = []
    t.mock.method(globalThis, 'fetch', async (url, opciones) => {
      if (opciones.method === 'GET') {
        if (url === '/api/v1/auctions/mine') return Response.json([item])
        if (url === '/api/v1/categories') return Response.json([{ id: 1, name: 'Hogar' }])
        if (url === '/api/v1/auth/csrf') return Response.json({ token: 'prueba' })
        throw Error(url)
      }
      escrituras.push([opciones.method, url, opciones.headers['X-CSRF-TOKEN']])
      return Response.json({ ...item, reviewRound: 2, canResubmit: false, status: 'PENDIENTE_REVISION' })
    })
    const root = nodo('root')
    const app = renderer.createApp(MisSubastas)
    app.provide(routerKey, {})
    const anterior = globalThis.document
    globalThis.document = new EventTarget()
    t.after(() => { app.unmount(); globalThis.document = anterior })
    app.mount(root)
    await esperar()
    const buscar = tag => recorrer(root).find(el => el.tag === tag)
    const texto = () => recorrer(root).map(el => el.texto).join(' ')
    assert.equal(buscar('img').props.src, item.imageUrl + '?v=3')
    const abrir = canResubmit ? 'Revisar cambios guardados y reenviar' : 'Editar y reenviar'
    recorrer(root).find(el => el.tag === 'button' && el.texto.includes(abrir)).props.onClick()
    await nextTick()
    buscar('form').props.onSubmit(new Event('submit'))
    await esperar()
    if (canResubmit) {
      assert.deepEqual(escrituras, [['POST', '/api/v1/auctions/17/resubmit?contentVersion=3', 'prueba']])
      assert.match(texto(), /Ronda 2/)
    } else {
      assert.deepEqual(escrituras, [])
      assert.match(texto(), /Haz al menos un cambio/)
    }
  })
}

test('T4-07 USER no consulta la bandeja ni el historial ADMIN', async t => {
  const anterior = sesion.usuario
  sesion.usuario = { id: 2, role: 'USER' }
  let consultas = 0
  t.mock.method(globalThis, 'fetch', async () => {
    consultas++
    return Response.json([], { status: 200 })
  })
  const root = nodo('root')
  const app = renderer.createApp(Bandeja)
  app.provide(routerKey, {})
  app.component('RouterLink', {
    props: ['to'],
    render() { return this.$slots.default() }
  })
  app.mount(root)
  t.after(() => {
    app.unmount()
    sesion.usuario = anterior
  })
  await esperar()
  const texto = recorrer(root).map(el => el.texto).join(' ')
  assert.match(texto, /No tienes permiso para acceder a esta sección/)
  assert.equal(consultas, 0)
})
