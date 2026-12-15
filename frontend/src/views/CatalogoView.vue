<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { obtenerCatalogoPublico, obtenerCategorias, obtenerDetallePublico } from '../services/subastas'
import { usarMock } from '../services/auth'
import { contador, restante, sincronizarPujas, sincronizarReloj } from '../services/estadoPujas.js'

const router = useRouter()

const subastas = ref([])
const categorias = ref([])
const categoriaSeleccionada = ref('')
const estadoSeleccionado = ref('')
const busqueda = ref('')
const pagina = ref(1)
const totalPaginas = ref(1)
const totalItems = ref(0)
const TAMANO_PAGINA = 6

const cargando = ref(true)
const error = ref('')

const moneda = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0,
})

const ahora = ref(performance.now())
let detener
let tick
let timerBusqueda
let generacionCatalogo = 0

function finalizada(item) {
  return item.status === 'FINALIZADA'
}

function etiquetaPrecio(item) {
  if (item.desactualizada) return 'Precio sin actualizar'
  return item.minNextBid > item.currentPrice || item.bidsCount ? 'Puja actual' : 'Precio inicial'
}

function tiempoRestante(item) {
  if (finalizada(item)) return 'Subasta finalizada'
  if (restante(item, ahora.value) === 0) return 'Cierre pendiente'
  return contador(restante(item, ahora.value))
}

// El resumen público incluye el precio inicial. Consultar solo las tarjetas visibles.
function refrescarTarjetas(id) {
  for (const item of subastas.value) {
    if (id != null && Number(item.id) !== id) continue
    if (item.sincronizando || (item.status === 'FINALIZADA' && item.referencia != null)) continue
    item.sincronizando = true
    obtenerDetallePublico(item.id)
      .then((detalle) => {
        const datos = sincronizarReloj(
          usarMock ? { ...detalle, serverTime: new Date().toISOString() } : detalle
        )
        if (item.imageUrl === null) datos.imageUrl = null
        Object.assign(item, datos, { desactualizada: false })
      })
      .catch((e) => {
        if (e.status === 404 || e.status === 403) {
          subastas.value = subastas.value.filter((s) => s !== item)
        } else {
          item.desactualizada = true
        }
      })
      .finally(() => {
        item.sincronizando = false
      })
  }
}

async function cargarCatalogo(nuevaPagina = pagina.value) {
  const generacion = ++generacionCatalogo
  cargando.value = true
  error.value = ''
  pagina.value = nuevaPagina

  try {
    const res = await obtenerCatalogoPublico({
      page: pagina.value,
      size: TAMANO_PAGINA,
      categoryId: categoriaSeleccionada.value,
      status: estadoSeleccionado.value,
      q: busqueda.value.trim(),
    })
    if (generacion !== generacionCatalogo) return
    subastas.value = res.items.map((item) => ({ ...item }))
    refrescarTarjetas()
    pagina.value = res.page
    totalPaginas.value = res.totalPages
    totalItems.value = res.totalItems
  } catch {
    if (generacion !== generacionCatalogo) return
    error.value = 'No pudimos cargar el catálogo. Revisa tu conexión e inténtalo de nuevo.'
  } finally {
    if (generacion === generacionCatalogo) cargando.value = false
  }
}

function aplicarFiltros() {
  window.clearTimeout(timerBusqueda)
  cargarCatalogo(1)
}

function alEscribirBusqueda() {
  ++generacionCatalogo
  window.clearTimeout(timerBusqueda)
  timerBusqueda = window.setTimeout(() => {
    cargarCatalogo(1)
  }, 250)
}

function limpiarFiltros() {
  window.clearTimeout(timerBusqueda)
  categoriaSeleccionada.value = ''
  estadoSeleccionado.value = ''
  busqueda.value = ''
  cargarCatalogo(1)
}

function irADetalle(id) {
  router.push({ name: 'detalle-subasta', params: { id } })
}

onMounted(async () => {
  tick = window.setInterval(() => {
    ahora.value = performance.now()
  }, 1000)
  detener = sincronizarPujas(refrescarTarjetas, 30000)
  const [cats] = await Promise.all([
    obtenerCategorias().catch(() => []),
    cargarCatalogo(1),
  ])
  categorias.value = Array.isArray(cats) ? cats : []
})

onBeforeUnmount(() => {
  ++generacionCatalogo
  detener?.()
  window.clearInterval(tick)
  window.clearTimeout(timerBusqueda)
})
</script>

<template>
  <section class="contenedor-catalogo">
    <header class="encabezado-catalogo">
      <div>
        <h1>Catálogo de subastas</h1>
        <p class="subtitulo">Explora los artículos disponibles y sigue el estado de cada subasta.</p>
      </div>
    </header>

    <div class="barra-filtros" role="region" aria-label="Filtros del catálogo">
      <div class="chips-estado">
        <button
          type="button"
          class="chip"
          :class="{ activo: estadoSeleccionado === '' }"
          @click="estadoSeleccionado = ''; aplicarFiltros()"
        >
          Todas
        </button>
        <button
          type="button"
          class="chip"
          :class="{ activo: estadoSeleccionado === 'ACTIVA' }"
          @click="estadoSeleccionado = 'ACTIVA'; aplicarFiltros()"
        >
          Activas
        </button>
        <button
          type="button"
          class="chip"
          :class="{ activo: estadoSeleccionado === 'FINALIZADA' }"
          @click="estadoSeleccionado = 'FINALIZADA'; aplicarFiltros()"
        >
          Finalizadas
        </button>
      </div>

      <div class="controles-secundarios">
        <div class="filtro-busqueda">
          <label for="filtro-buscar" class="sr-only">Buscar subastas</label>
          <input
            id="filtro-buscar"
            v-model="busqueda"
            type="search"
            placeholder="Buscar por título"
            @input="alEscribirBusqueda"
            @keydown.enter.prevent="aplicarFiltros"
          />
        </div>

        <div class="filtro-categoria">
          <label for="filtro-cat" class="sr-only">Categoría</label>
          <select id="filtro-cat" v-model="categoriaSeleccionada" @change="aplicarFiltros">
            <option value="">Todas las categorías</option>
            <option v-for="c in categorias" :key="c.id" :value="c.id">{{ c.name }}</option>
          </select>
        </div>
      </div>
    </div>

    <div v-if="error" class="estado-caja error-caja" role="alert">
      <p>{{ error }}</p>
      <button type="button" class="btn-secundario" @click="cargarCatalogo(pagina)">Reintentar</button>
    </div>

    <div v-else-if="cargando" class="estado-caja" role="status">
      <p>Cargando catálogo…</p>
    </div>

    <div v-else-if="!subastas.length" class="estado-caja">
      <h2>No hay subastas disponibles</h2>
      <p v-if="categoriaSeleccionada || estadoSeleccionado || busqueda.trim()">
        No encontramos artículos con los filtros seleccionados.
      </p>
      <p v-else>
        Aún no hay subastas activas o finalizadas en el catálogo.
      </p>
      <button
        v-if="categoriaSeleccionada || estadoSeleccionado || busqueda.trim()"
        type="button"
        class="btn-secundario"
        @click="limpiarFiltros"
      >
        Limpiar filtros
      </button>
    </div>

    <template v-else>
      <div class="rejilla-catalogo">
        <article
          v-for="item in subastas"
          :key="item.id"
          class="tarjeta-producto"
          @click="irADetalle(item.id)"
        >
          <div class="imagen-producto">
            <img
              v-if="item.imageUrl"
              @error="item.imageUrl = null"
              :src="item.imageUrl"
              :alt="item.title"
            />
            <div v-else class="placeholder-producto" aria-hidden="true">
              <svg width="36" height="36" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6">
                <rect x="3" y="3" width="18" height="18" rx="3" />
                <circle cx="8.5" cy="8.5" r="1.5" />
                <path d="M21 15l-5-5L5 21" stroke-linecap="round" stroke-linejoin="round" />
              </svg>
            </div>
            <span
              class="insignia-estado"
              :class="!finalizada(item) ? 'estado-activa' : 'estado-finalizada'"
            >
              {{ !finalizada(item) ? 'Activa' : 'Finalizada' }}
            </span>
          </div>

          <div class="cuerpo-producto">
            <span class="categoria-producto">{{ item.categoryName || item.category?.name || 'General' }}</span>
            <h2 class="titulo-producto">{{ item.title }}</h2>

            <div class="bloque-precio">
              <span class="etiqueta-precio">
                {{ etiquetaPrecio(item) }}
              </span>
              <strong class="valor-precio">
                {{ moneda.format(Number(item.currentPrice ?? item.startingPrice ?? 0)) }} COP
              </strong>
            </div>

            <div class="pie-producto">
              <span class="tiempo-producto">{{ tiempoRestante(item) }}</span>
              <span v-if="item.bidsCount != null" class="pujas-producto">
                {{ Number(item.bidsCount || 0) }} {{ Number(item.bidsCount || 0) === 1 ? 'puja' : 'pujas' }}
              </span>
            </div>

            <button type="button" class="btn-ver-detalle" @click.stop="irADetalle(item.id)">
              Ver detalle
            </button>
          </div>
        </article>
      </div>

      <nav class="paginacion" aria-label="Paginación del catálogo">
        <span class="info-paginacion">
          Página {{ pagina }} de {{ totalPaginas }} · {{ totalItems }} {{ totalItems === 1 ? 'subasta' : 'subastas' }}
        </span>
        <div class="controles-paginacion">
          <button
            type="button"
            class="btn-pagina"
            :disabled="pagina <= 1"
            @click="cargarCatalogo(pagina - 1)"
          >
            Anterior
          </button>
          <button
            type="button"
            class="btn-pagina"
            :disabled="pagina >= totalPaginas"
            @click="cargarCatalogo(pagina + 1)"
          >
            Siguiente
          </button>
        </div>
      </nav>
    </template>
  </section>
</template>

<style scoped>
.contenedor-catalogo {
  max-width: 1080px;
}

.encabezado-catalogo {
  margin-bottom: 1.25rem;
}

.barra-filtros {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 0.75rem;
  flex-wrap: wrap;
  margin-bottom: 1.5rem;
}

.chips-estado {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
}

.controles-secundarios {
  display: flex;
  gap: 0.6rem;
  flex-wrap: wrap;
  align-items: center;
}

.chip {
  padding: 0.45rem 1rem;
  border: 1px solid var(--borde);
  border-radius: 999px;
  background: var(--superficie);
  color: var(--texto);
  font: inherit;
  font-size: 0.9rem;
  cursor: pointer;
}

.chip:hover {
  border-color: var(--primario);
}

.chip.activo {
  background: var(--primario);
  color: var(--primario-texto);
  border-color: var(--primario);
  font-weight: 600;
}

.filtro-busqueda input {
  min-width: 220px;
  padding: 0.5rem 0.85rem;
  border: 1px solid var(--borde-campo);
  border-radius: 10px;
  background: var(--superficie);
  color: var(--texto);
  font: inherit;
  font-size: 0.9rem;
}

.filtro-categoria select {
  padding: 0.5rem 0.85rem;
  border: 1px solid var(--borde-campo);
  border-radius: 10px;
  background: var(--superficie);
  color: var(--texto);
  font: inherit;
  font-size: 0.9rem;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
}

.rejilla-catalogo {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 1.25rem;
}

.tarjeta-producto {
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 14px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  cursor: pointer;
  transition: transform 0.12s ease, border-color 0.12s ease;
}

.tarjeta-producto:hover {
  transform: translateY(-2px);
  border-color: var(--primario);
}

.imagen-producto {
  position: relative;
  height: 176px;
  background: var(--menta);
  color: var(--menta-texto);
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.imagen-producto img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.insignia-estado {
  position: absolute;
  top: 0.75rem;
  right: 0.75rem;
  padding: 0.25rem 0.7rem;
  border-radius: 999px;
  font-size: 0.78rem;
  font-weight: 700;
}

.estado-activa {
  background: var(--primario);
  color: var(--primario-texto);
}

.estado-finalizada {
  background: var(--superficie);
  color: var(--suave);
  border: 1px solid var(--borde);
}

.cuerpo-producto {
  padding: 1.1rem;
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
  flex: 1;
}

.categoria-producto {
  font-size: 0.8rem;
  font-weight: 600;
  color: var(--enlace);
}

.titulo-producto {
  margin: 0;
  font-size: 1.05rem;
  line-height: 1.35;
  color: var(--texto);
}

.bloque-precio {
  margin-top: 0.35rem;
  display: flex;
  flex-direction: column;
}

.etiqueta-precio {
  font-size: 0.78rem;
  color: var(--suave);
}

.valor-precio {
  font-size: 1.15rem;
  font-weight: 700;
  color: var(--texto);
}

.pie-producto {
  margin-top: auto;
  padding-top: 0.65rem;
  border-top: 1px solid var(--borde);
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 0.84rem;
  color: var(--suave);
}

.btn-ver-detalle {
  margin-top: 0.65rem;
  width: 100%;
  padding: 0.55rem 0.9rem;
  border: 0;
  border-radius: 10px;
  background: var(--menta);
  color: var(--menta-texto);
  font: inherit;
  font-size: 0.9rem;
  font-weight: 600;
  cursor: pointer;
}

.tarjeta-producto:hover .btn-ver-detalle {
  background: var(--primario);
  color: var(--primario-texto);
}

.paginacion {
  margin-top: 1.75rem;
  padding-top: 1rem;
  border-top: 1px solid var(--borde);
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 1rem;
  flex-wrap: wrap;
}

.info-paginacion {
  font-size: 0.9rem;
  color: var(--suave);
}

.controles-paginacion {
  display: flex;
  gap: 0.5rem;
}

.btn-pagina,
.btn-secundario {
  padding: 0.55rem 1rem;
  border: 1px solid var(--borde);
  border-radius: 10px;
  background: var(--superficie);
  color: var(--texto);
  font: inherit;
  font-size: 0.9rem;
  font-weight: 600;
  cursor: pointer;
}

.btn-pagina:hover:not(:disabled) {
  border-color: var(--primario);
}

.btn-pagina:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.estado-caja {
  text-align: center;
  padding: 2.5rem 1.25rem;
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 14px;
  color: var(--suave);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 0.65rem;
}

.estado-caja h2,
.estado-caja p {
  margin: 0;
}

.error-caja {
  background: var(--error-fondo);
  border-color: var(--error-borde);
  color: var(--error-texto);
}

@media (max-width: 680px) {
  .controles-secundarios,
  .filtro-busqueda,
  .filtro-busqueda input,
  .filtro-categoria,
  .filtro-categoria select {
    width: 100%;
    min-width: 0;
  }
}
</style>