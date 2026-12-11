<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { obtenerDetallePublico } from '../services/subastas'
import {
  obtenerHistorialOfertas,
  releerLiderSubasta,
  suscribirCambiosPuja,
} from '../services/pujas'
import FormularioPuja from '../components/FormularioPuja.vue'

const INTERVALO_SONDEO_MS = 8000

const route = useRoute()
const router = useRouter()

const subasta = ref(null)
const historialOfertas = ref([])
const cargando = ref(true)
const error = ref('')
const noDisponible = ref(false)
const mostrarTodoHistorial = ref(false)
const refrescandoSondeo = ref(false)

let idSondeo = null
let desuscribirCanal = null

const moneda = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0,
})

const tiempoVencido = computed(() => {
  if (!subasta.value) return false
  if (subasta.value.status === 'FINALIZADA') return true
  if (!subasta.value.endsAt) return false
  return new Date(subasta.value.endsAt).getTime() <= Date.now()
})

const estadoVisible = computed(() => (tiempoVencido.value ? 'FINALIZADA' : subasta.value?.status))

const hayOfertas = computed(
  () => Number(subasta.value?.bidsCount || 0) > 0 || historialOfertas.value.length > 0
)

const ofertasVisibles = computed(() =>
  mostrarTodoHistorial.value ? historialOfertas.value : historialOfertas.value.slice(0, 5)
)

function formatearFechaHora(iso) {
  if (!iso) return 'No disponible'
  const fecha = new Date(iso)
  if (Number.isNaN(fecha.getTime())) return 'No disponible'
  return fecha.toLocaleDateString('es-CO', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  })
}

function tiempoRelativo(iso) {
  if (!iso) return 'recién'
  const diffSeg = Math.max(0, Math.floor((Date.now() - new Date(iso).getTime()) / 1000))
  if (diffSeg < 60) return 'hace un momento'
  const min = Math.floor(diffSeg / 60)
  if (min < 60) return `hace ${min} min`
  const horas = Math.floor(min / 60)
  if (horas < 24) return `hace ${horas} h`
  const dias = Math.floor(horas / 24)
  return `hace ${dias} d`
}

function tiempoRestante(item) {
  if (!item) return ''
  if (estadoVisible.value === 'FINALIZADA') return 'Subasta finalizada'
  if (!item.endsAt) return `Duración ${item.durationHours || 24} h`
  const diffMs = new Date(item.endsAt).getTime() - Date.now()
  if (Number.isNaN(diffMs)) return ''
  if (diffMs <= 0) return 'Cierre inminente'

  const minutosTotales = Math.floor(diffMs / 60000)
  const horas = Math.floor(minutosTotales / 60)
  const minutos = minutosTotales % 60
  if (horas >= 24) {
    const dias = Math.floor(horas / 24)
    const horasResto = horas % 24
    return `${dias} d ${horasResto} h ${minutos} min`
  }
  return `${horas} h ${minutos} min`
}

function aplicarEstadoLider(estado) {
  if (!subasta.value || !estado) return
  const historialActualizado = Array.isArray(estado.history)
    ? estado.history
    : historialOfertas.value

  if (Array.isArray(estado.history)) {
    historialOfertas.value = estado.history
  }

  subasta.value = {
    ...subasta.value,
    currentPrice: estado.currentPrice ?? historialActualizado[0]?.amount ?? subasta.value.currentPrice,
    bidsCount:
      estado.bidsCount ??
      Math.max(historialActualizado.length, Number(subasta.value.bidsCount || 0)),
    status: estado.status || subasta.value.status,
    endsAt: estado.endsAt || subasta.value.endsAt,
  }
}

async function refrescarEnSondeo() {
  if (!subasta.value?.id || estadoVisible.value === 'FINALIZADA') return
  if (typeof document !== 'undefined' && document.hidden) return
  if (refrescandoSondeo.value) return

  refrescandoSondeo.value = true
  try {
    const estadoLider = await releerLiderSubasta(subasta.value.id, subasta.value)
    aplicarEstadoLider(estadoLider)
  } catch {
    // Error transitorio de sondeo ignorado para no interrumpir la vista
  } finally {
    refrescandoSondeo.value = false
  }
}

function detenerSincronizacion() {
  if (idSondeo !== null) {
    window.clearInterval(idSondeo)
    idSondeo = null
  }
  if (desuscribirCanal) {
    desuscribirCanal()
    desuscribirCanal = null
  }
}

function iniciarSincronizacion(idSubasta) {
  detenerSincronizacion()
  desuscribirCanal = suscribirCambiosPuja((subastaNotificada) => {
    if (subastaNotificada == null || Number(subastaNotificada) === Number(idSubasta)) {
      refrescarEnSondeo()
    }
  })
  idSondeo = window.setInterval(refrescarEnSondeo, INTERVALO_SONDEO_MS)
}

async function cargarDetalle(id) {
  detenerSincronizacion()
  cargando.value = true
  error.value = ''
  noDisponible.value = false
  subasta.value = null
  historialOfertas.value = []
  mostrarTodoHistorial.value = false

  try {
    const [detalle, historial] = await Promise.all([
      obtenerDetallePublico(id),
      obtenerHistorialOfertas(id).catch(() => []),
    ])
    subasta.value = detalle
    historialOfertas.value = historial

    if (historial.length > 0) {
      aplicarEstadoLider({
        currentPrice: historial[0].amount,
        bidsCount: Math.max(historial.length, Number(detalle?.bidsCount || 0)),
        history: historial,
      })
    }

    if (detalle?.status !== 'FINALIZADA') {
      iniciarSincronizacion(id)
    }
  } catch (e) {
    if (e.status === 404 || e.status === 403) {
      noDisponible.value = true
      error.value = 'Esta subasta no existe o aún no está disponible al público.'
    } else {
      error.value = 'No pudimos cargar el detalle de la subasta. Inténtalo de nuevo.'
    }
  } finally {
    cargando.value = false
  }
}

watch(
  () => route.params.id,
  (nuevoId) => {
    if (nuevoId) cargarDetalle(nuevoId)
  },
  { immediate: true }
)

onBeforeUnmount(() => {
  detenerSincronizacion()
})
</script>

<template>
  <section class="contenedor-detalle">
    <button type="button" class="btn-volver" @click="router.push({ name: 'catalogo' })">
      &lt; Volver al catálogo
    </button>

    <div v-if="cargando" class="estado-caja" role="status">
      <p>Cargando detalle de la subasta…</p>
    </div>

    <div v-else-if="error" class="estado-caja" :class="{ 'error-caja': !noDisponible }" role="alert">
      <h2>{{ noDisponible ? 'Subasta no disponible' : 'Error al cargar' }}</h2>
      <p>{{ error }}</p>
      <div class="acciones-estado">
        <button type="button" class="btn-primario" @click="router.push({ name: 'catalogo' })">
          Ir al catálogo
        </button>
        <button
          v-if="!noDisponible"
          type="button"
          class="btn-secundario"
          @click="cargarDetalle(route.params.id)"
        >
          Reintentar
        </button>
      </div>
    </div>

    <article v-else-if="subasta" class="ficha-subasta">
      <div class="columna-imagen">
        <div class="marco-imagen">
          <img v-if="subasta.imageUrl" :src="subasta.imageUrl" :alt="subasta.title" />
          <div v-else class="placeholder-imagen" aria-hidden="true">
            <svg width="52" height="52" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
              <rect x="3" y="3" width="18" height="18" rx="3" />
              <circle cx="8.5" cy="8.5" r="1.5" />
              <path d="M21 15l-5-5L5 21" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </div>
        </div>

        <div class="tarjeta-fechas">
          <h3>Cronograma de la subasta</h3>
          <dl class="lista-fechas">
            <div>
              <dt>Inicio</dt>
              <dd>{{ formatearFechaHora(subasta.startsAt) }}</dd>
            </div>
            <div>
              <dt>Cierre</dt>
              <dd>{{ formatearFechaHora(subasta.endsAt) }}</dd>
            </div>
            <div>
              <dt>Duración total</dt>
              <dd>{{ subasta.durationHours }} horas</dd>
            </div>
          </dl>
        </div>
      </div>

      <div class="columna-info">
        <div class="cabecera-tags">
          <span class="etiqueta-categoria">
            {{ subasta.categoryName || subasta.category?.name || 'General' }}
          </span>
          <span
            class="insignia-estado"
            :class="estadoVisible === 'ACTIVA' ? 'estado-activa' : 'estado-finalizada'"
          >
            {{ estadoVisible === 'ACTIVA' ? 'Activa' : 'Finalizada' }}
          </span>
        </div>

        <h1>{{ subasta.title }}</h1>

        <p class="vendedor-publico">
          Publicado por <strong>{{ subasta.sellerName || subasta.seller?.fullName || 'Vendedor verificado' }}</strong>
        </p>

        <div class="panel-puja">
          <div class="fila-precios">
            <div>
              <span class="etiqueta-dato">
                {{ hayOfertas ? 'Oferta líder' : 'Precio inicial' }}
              </span>
              <strong class="monto-principal">
                {{ moneda.format(Number(subasta.currentPrice ?? subasta.startingPrice ?? 0)) }} COP
              </strong>
            </div>

            <div class="bloque-tiempo">
              <span class="etiqueta-dato">Tiempo restante</span>
              <strong class="valor-tiempo">{{ tiempoRestante(subasta) }}</strong>
            </div>
          </div>

          <p class="resumen-pujas">
            Precio inicial: {{ moneda.format(Number(subasta.startingPrice || 0)) }} COP ·
            {{ Number(subasta.bidsCount || historialOfertas.length || 0) }}
            {{ Number(subasta.bidsCount || historialOfertas.length || 0) === 1 ? 'puja registrada' : 'pujas registradas' }}
          </p>

          <FormularioPuja
            :subasta="subasta"
            :tiempo-vencido="tiempoVencido"
            @puja-registrada="aplicarEstadoLider"
            @lider-actualizado="aplicarEstadoLider"
          />

          <div v-if="estadoVisible === 'FINALIZADA'" class="caja-finalizada">
            <button
              type="button"
              class="btn-secundario"
              @click="router.push({ name: 'resultado-subasta', params: { id: subasta.id } })"
            >
              Ver resultado de la subasta
            </button>
          </div>
        </div>

        <section class="bloque-descripcion">
          <h2>Descripción del artículo</h2>
          <p>{{ subasta.description }}</p>
        </section>

        <section class="bloque-historial">
          <div class="cabecera-historial">
            <h2>Historial de ofertas</h2>
            <p class="nota-privacidad">
              Se muestran alias anónimo, importe y fecha/hora; nunca se exponen correos ni identidad privada.
            </p>
          </div>

          <div v-if="historialOfertas.length === 0" class="historial-vacio">
            <strong>Aún no hay ofertas</strong>
            <span>
              El precio actual es el precio inicial: {{ moneda.format(Number(subasta.startingPrice || 0)) }} COP. Sé el primero en ofertar.
            </span>
          </div>

          <ul v-else class="lista-historial">
            <li v-for="(oferta, idx) in ofertasVisibles" :key="oferta.id" class="fila-oferta">
              <div class="datos-oferta">
                <div class="monto-y-badge">
                  <strong>{{ moneda.format(oferta.amount) }} COP</strong>
                  <span v-if="idx === 0" class="badge-lider">Líder</span>
                </div>
                <span class="alias-anonimo">{{ oferta.alias || `Postor #${historialOfertas.length - idx}` }}</span>
              </div>
              <div class="meta-fecha">
                <span class="tiempo-oferta">{{ tiempoRelativo(oferta.createdAt) }}</span>
                <span class="fecha-corta">{{ formatearFechaHora(oferta.createdAt) }}</span>
              </div>
            </li>
          </ul>

          <button
            v-if="historialOfertas.length > 5"
            type="button"
            class="btn-secundario btn-ver-mas"
            @click="mostrarTodoHistorial = !mostrarTodoHistorial"
          >
            {{ mostrarTodoHistorial ? 'Ver menos ofertas' : 'Ver más ofertas' }}
          </button>
        </section>
      </div>
    </article>
  </section>
</template>

<style scoped>
.contenedor-detalle {
  max-width: 1020px;
}

.btn-volver {
  border: 0;
  background: transparent;
  color: var(--enlace);
  font: inherit;
  font-weight: 600;
  padding: 0.35rem 0;
  margin-bottom: 1rem;
  cursor: pointer;
}

.ficha-subasta {
  display: grid;
  grid-template-columns: minmax(260px, 400px) 1fr;
  gap: 2rem;
  align-items: start;
}

.columna-imagen {
  display: flex;
  flex-direction: column;
  gap: 1rem;
}

.marco-imagen {
  border-radius: 16px;
  background: var(--menta);
  color: var(--menta-texto);
  border: 1px solid var(--borde);
  min-height: 290px;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.marco-imagen img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.tarjeta-fechas {
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 14px;
  padding: 1.1rem 1.25rem;
}

.tarjeta-fechas h3 {
  margin: 0 0 0.75rem;
  font-size: 0.95rem;
  color: var(--texto);
}

.lista-fechas {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 0.6rem;
}

.lista-fechas div {
  display: flex;
  justify-content: space-between;
  gap: 0.75rem;
  font-size: 0.88rem;
}

.lista-fechas dt {
  color: var(--suave);
}

.lista-fechas dd {
  margin: 0;
  font-weight: 600;
  color: var(--texto);
  text-align: right;
}

.columna-info {
  display: flex;
  flex-direction: column;
  gap: 0.85rem;
}

.cabecera-tags {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  flex-wrap: wrap;
}

.etiqueta-categoria {
  font-size: 0.85rem;
  font-weight: 600;
  color: var(--enlace);
}

.insignia-estado {
  padding: 0.25rem 0.75rem;
  border-radius: 999px;
  font-size: 0.8rem;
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

.columna-info h1 {
  margin: 0;
  font-size: 1.65rem;
  line-height: 1.25;
}

.vendedor-publico {
  margin: 0;
  font-size: 0.92rem;
  color: var(--suave);
}

.panel-puja {
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 14px;
  padding: 1.25rem;
  display: flex;
  flex-direction: column;
  gap: 0.85rem;
}

.fila-precios {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 1rem;
  flex-wrap: wrap;
}

.etiqueta-dato {
  display: block;
  font-size: 0.82rem;
  color: var(--suave);
  margin-bottom: 0.2rem;
}

.monto-principal {
  font-size: 1.55rem;
  font-weight: 700;
  color: var(--texto);
}

.valor-tiempo {
  font-size: 1.05rem;
  font-weight: 700;
  color: var(--enlace);
}

.resumen-pujas {
  margin: 0;
  font-size: 0.88rem;
  color: var(--suave);
}

.caja-finalizada {
  padding-top: 0.65rem;
  border-top: 1px solid var(--borde);
  display: flex;
  justify-content: flex-end;
}

.bloque-descripcion,
.bloque-historial {
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 14px;
  padding: 1.15rem 1.25rem;
}

.bloque-descripcion h2,
.bloque-historial h2 {
  margin: 0 0 0.45rem;
  font-size: 1.05rem;
}

.bloque-descripcion p {
  margin: 0;
  line-height: 1.6;
  color: var(--texto);
}

.nota-privacidad {
  margin: 0 0 0.85rem;
  font-size: 0.84rem;
  color: var(--suave);
}

.historial-vacio {
  display: flex;
  flex-direction: column;
  gap: 0.25rem;
  padding: 0.75rem;
  border-radius: 10px;
  background: var(--fondo);
  font-size: 0.88rem;
  color: var(--suave);
}

.lista-historial {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.55rem;
}

.fila-oferta {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 0.75rem;
  padding: 0.55rem 0.75rem;
  border-radius: 10px;
  background: var(--fondo);
}

.datos-oferta {
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
}

.monto-y-badge {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.alias-anonimo {
  font-size: 0.8rem;
  font-weight: 600;
  color: var(--suave);
}

.badge-lider {
  padding: 0.15rem 0.55rem;
  border-radius: 999px;
  font-size: 0.75rem;
  font-weight: 700;
  background: var(--menta);
  color: var(--menta-texto);
}

.meta-fecha {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 0.15rem;
}

.tiempo-oferta {
  font-size: 0.82rem;
  color: var(--suave);
}

.fecha-corta {
  font-size: 0.76rem;
  color: var(--suave);
}

.btn-ver-mas {
  margin-top: 0.75rem;
  width: 100%;
}

.btn-primario {
  padding: 0.65rem 1.2rem;
  border: 0;
  border-radius: 10px;
  background: var(--primario);
  color: var(--primario-texto);
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}

.btn-secundario {
  padding: 0.6rem 1.1rem;
  border: 0;
  border-radius: 10px;
  background: var(--menta);
  color: var(--menta-texto);
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}

.estado-caja {
  text-align: center;
  padding: 2.5rem 1.25rem;
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 14px;
  color: var(--suave);
}

.estado-caja h2 {
  margin: 0 0 0.35rem;
}

.acciones-estado {
  margin-top: 1rem;
  display: flex;
  justify-content: center;
  gap: 0.75rem;
  flex-wrap: wrap;
}

.error-caja {
  background: var(--error-fondo);
  border-color: var(--error-borde);
  color: var(--error-texto);
}

@media (max-width: 780px) {
  .ficha-subasta {
    grid-template-columns: 1fr;
  }
}
</style>