import test from 'node:test'
import assert from 'node:assert/strict'
import { setTimeout as pausa } from 'node:timers/promises'
import { build } from 'vite'
import vue from '@vitejs/plugin-vue'
import { createRenderer } from 'vue'
import { routerKey } from 'vue-router'

// T4-03: la vista de resultado sobre los servicios simulados reales (VITE_USAR_MOCK=true).
const entrada = 'virtual:resultado-mock'
const [bundle] = await build({
  configFile: false, envFile: false, logLevel: 'error',
  define: { 'import.meta.env.VITE_USAR_MOCK': '"true"' },
  plugins: [vue(), {
    name: 'resultado-mock', enforce: 'pre',
    resolveId(id) {
      if (id === entrada) return id
      if (id === 'vue' || id === 'vue-router') return { id: import.meta.resolve(id), external: true }
    },
    load(id) {
      if (id === entrada) return "export { default as Resultado } from '/src/views/ResultadoSubasta.vue'"
    },
  }],
  build: { write: false, minify: false, lib: { entry: entrada, formats: ['es'] },
    rolldownOptions: { input: entrada } },
})
const codigo = bundle.output.find(item => item.type === 'chunk').code
const { Resultado } = await import('data:text/javascript;base64,' + Buffer.from(codigo).toString('base64'))

const nodo = (tag, texto = '') => ({ tag, texto, hijos: [] })
function quitar(el) {
  if (el.padre) el.padre.hijos.splice(el.padre.hijos.indexOf(el), 1)
  el.padre = null
}
const renderer = createRenderer({
  createElement: tag => nodo(tag),
  createText: texto => nodo('#texto', texto),
  createComment: () => nodo('#comentario'),
  setText(el, texto) { el.texto = texto },
  setElementText(el, texto) { el.texto = texto; el.hijos = [] },
  patchProp() {},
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
const texto = el => (el.tag === '#comentario' ? '' : el.texto + el.hijos.map(texto).join(' '))

async function montar(id) {
  globalThis.window = { localStorage: { getItem: () => null, setItem() {} } }
  const raiz = nodo('raiz')
  const app = renderer.createApp(Resultado, { id })
  app.provide(routerKey, { push() {} })
  app.mount(raiz)
  await pausa(900) // los servicios simulados responden con retardo
  const visible = texto(raiz).replace(/\s+/g, ' ')
  app.unmount()
  return visible
}

test('una subasta finalizada con pujas muestra ganador, importe y total', async () => {
  const visible = await montar(304)
  assert.match(visible, /Ganador/)
  assert.match(visible, /360\.000/)
  assert.match(visible, /7 pujas registradas/)
  assert.doesNotMatch(visible, /Sin ofertas|NaN/)
})

test('una subasta finalizada sin ofertas lo dice y no declara ganador', async () => {
  const visible = await montar(307)
  assert.match(visible, /Sin ofertas/)
  assert.doesNotMatch(visible, /Ganador|NaN/)
})
