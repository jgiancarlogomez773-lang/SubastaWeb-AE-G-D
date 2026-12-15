<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { sesion } from '../stores/sesion'
import { obtenerMisOfertas } from '../services/pujas'
import { sincronizarPujas } from '../services/estadoPujas.js'

const router = useRouter()
const ofertas = ref([])
const cargando = ref(true)
const error = ref('')
const filtroEstado = ref('TODAS')
let detenerSincronizacion = null
let generacionOfertas = 0

const moneda = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0,
})

const ofertasFiltradas = computed(() => {
  if (filtroEstado.value === 'LIDERANDO') {
    return ofertas.value.filter((o) => o.auctionStatus === 'ACTIVA' && o.isLeading)
  }
  if (filtroEstado.value === 'SUPERADAS') {
    return ofertas.value.filter((o) => o.auctionStatus === 'ACTIVA' && !o.isLeading)
  }
  if (filtroEstado.value === 'FINALIZADAS') {
    return ofertas.value.filter((o) => o.auctionStatus === 'FINALIZADA')
  }
  return ofertas.value
})

function formatearFechaHora(iso) {
  if (!iso) return 'Fecha no disponible'
  const fecha = new Date(iso)
  if (Number.isNaN(fecha.getTime())) return 'Fecha no disponible'
  return fecha.toLocaleDateString('es-CO', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  })
}

function etiquetaEstado(oferta) {
  if (oferta.auctionStatus === 'FINALIZADA') {
    return oferta.isLeading ? 'Ganada' : 'Finalizada · Superada'
  }
  return oferta.isLeading ? 'Oferta líder' : 'Superada'
}

function claseEstado(oferta) {
  if (oferta.auctionStatus === 'FINALIZADA') {
    return oferta.isLeading ? 'badge-ganada' : 'badge-finalizada'
  }
  return oferta.isLeading ? 'badge-lider' : 'badge-superada'
}

async function cargar() {
  const generacion = ++generacionOfertas
  cargando.value = true
  error.value = ''
  try {
    const datos = await obtenerMisOfertas()
    if (generacion !== generacionOfertas) return
    ofertas.value = datos
  } catch (e) {
    if (generacion !== generacionOfertas) return
    error.value = e?.message || 'No pudimos cargar tu historial de ofertas.'
  } finally {
    if (generacion === generacionOfertas) cargando.value = false
  }
}

onMounted(() => {
  cargar()
  detenerSincronizacion = sincronizarPujas(() => {
    cargar()
  })
})

onBeforeUnmount(() => {
  ++generacionOfertas
  detenerSincronizacion?.()
})
</script>

<template>
  <section class="contenedor-ofertas">
    <header class="cabecera">
      <div>
        <h1>Mis ofertas</h1>
        <p class="subtitulo">
          Historial personal de pujas realizadas con tu cuenta<strong v-if="sesion.usuario?.name"> ({{ sesion.usuario.name }})</strong>, ordenadas de la más reciente a la más antigua.
        </p>
      </div>

      <button type="button" class="btn-primario" @click="router.push({ name: 'catalogo' })">
        Explorar catálogo
      </button>
    </header>

    <div v-if="!cargando && !error && ofertas.length > 0" class="barra-filtros" role="group" aria-label="Filtrar mis ofertas">
      <button
        type="button"
        class="chip-filtro"
        :class="{ activo: filtroEstado === 'TODAS' }"
        @click="filtroEstado = 'TODAS'"
      >
        Todas ({{ ofertas.length }})
      </button>
      <button
        type="button"
        class="chip-filtro"
        :class="{ activo: filtroEstado === 'LIDERANDO' }"
        @click="filtroEstado = 'LIDERANDO'"
      >
        Liderando
      </button>
      <button
        type="button"
        class="chip-filtro"
        :class="{ activo: filtroEstado === 'SUPERADAS' }"
        @click="filtroEstado = 'SUPERADAS'"
      >
        Superadas
      </button>
      <button
        type="button"
        class="chip-filtro"
        :class="{ activo: filtroEstado === 'FINALIZADAS' }"
        @click="filtroEstado = 'FINALIZADAS'"
      >
        Finalizadas
      </button>
    </div>

    <div v-if="cargando" class="estado-caja" role="status">
      <p>Cargando tus ofertas…</p>
    </div>

    <div v-else-if="error" class="estado-caja error-caja" role="alert">
      <h2>Error al cargar tus ofertas</h2>
      <p>{{ error }}</p>
      <button type="button" class="btn-secundario" @click="cargar">Reintentar</button>
    </div>

    <div v-else-if="ofertas.length === 0" class="estado-caja" role="status">
      <h2>Aún no has realizado ofertas</h2>
      <p>Cuando participes en una subasta activa, tus pujas aparecerán aquí ordenadas por fecha.</p>
      <button type="button" class="btn-primario" @click="router.push({ name: 'catalogo' })">
        Ir al catálogo
      </button>
    </div>

    <div v-else-if="ofertasFiltradas.length === 0" class="estado-caja" role="status">
      <p>No tienes ofertas en esta categoría de filtro.</p>
      <button type="button" class="btn-secundario" @click="filtroEstado = 'TODAS'">
        Ver todas mis ofertas
      </button>
    </div>

    <ul v-else class="lista-ofertas">
      <li v-for="oferta in ofertasFiltradas" :key="oferta.id" class="tarjeta-oferta">
        <div class="info-principal">
          <div class="meta-superior">
            <span class="etiqueta-categoria">{{ oferta.categoryName }}</span>
            <span class="insignia" :class="claseEstado(oferta)">
              {{ etiquetaEstado(oferta) }}
            </span>
          </div>

          <h2 class="titulo-subasta">{{ oferta.auctionTitle }}</h2>
          <p class="fecha-oferta">Ofertado el {{ formatearFechaHora(oferta.placedAt) }}</p>
        </div>

        <div class="bloque-montos">
          <div class="dato-monto">
            <span class="etiqueta-monto">Tu oferta</span>
            <strong class="valor-oferta">{{ moneda.format(oferta.amount) }} COP</strong>
          </div>

          <div v-if="!oferta.isLeading" class="dato-monto">
            <span class="etiqueta-monto">Oferta líder actual</span>
            <span class="valor-actual">{{ moneda.format(oferta.currentPrice) }} COP</span>
          </div>

          <router-link
            :to="{ name: 'detalle-subasta', params: { id: oferta.auctionId } }"
            class="btn-secundario enlace-subasta"
          >
            {{ oferta.auctionStatus === 'FINALIZADA' ? 'Ver subasta' : 'Ir a pujar' }}
          </router-link>
        </div>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.contenedor-ofertas {
  max-width: 960px;
  display: flex;
  flex-direction: column;
  gap: 1.25rem;
}

.cabecera {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 1rem;
  flex-wrap: wrap;
}

.cabecera h1 {
  margin: 0;
  font-size: 1.65rem;
}

.subtitulo {
  margin: 0.3rem 0 0;
  color: var(--suave);
  font-size: 0.94rem;
}

.barra-filtros {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
}

.chip-filtro {
  min-height: 38px;
  padding: 0.45rem 0.95rem;
  border-radius: 999px;
  border: 1px solid var(--borde);
  background: var(--superficie);
  color: var(--texto);
  font: inherit;
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
}

.chip-filtro.activo {
  background: var(--primario);
  color: var(--primario-texto);
  border-color: var(--primario);
}

.lista-ofertas {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.85rem;
}

.tarjeta-oferta {
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 14px;
  padding: 1.15rem 1.3rem;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 1.25rem;
  flex-wrap: wrap;
}

.info-principal {
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
  min-width: 220px;
  flex: 1;
}

.meta-superior {
  display: flex;
  align-items: center;
  gap: 0.6rem;
  flex-wrap: wrap;
}

.etiqueta-categoria {
  font-size: 0.82rem;
  font-weight: 600;
  color: var(--enlace);
}

.insignia {
  padding: 0.2rem 0.65rem;
  border-radius: 999px;
  font-size: 0.78rem;
  font-weight: 700;
}

.badge-lider,
.badge-ganada {
  background: var(--menta);
  color: var(--menta-texto);
}

.badge-superada {
  background: var(--error-fondo);
  color: var(--error-texto);
  border: 1px solid var(--error-borde);
}

.badge-finalizada {
  background: var(--fondo);
  color: var(--suave);
  border: 1px solid var(--borde);
}

.titulo-subasta {
  margin: 0;
  font-size: 1.1rem;
  line-height: 1.3;
}

.fecha-oferta {
  margin: 0;
  font-size: 0.85rem;
  color: var(--suave);
}

.bloque-montos {
  display: flex;
  align-items: center;
  gap: 1.25rem;
  flex-wrap: wrap;
}

.dato-monto {
  display: flex;
  flex-direction: column;
  gap: 0.15rem;
}

.etiqueta-monto {
  font-size: 0.78rem;
  color: var(--suave);
}

.valor-oferta {
  font-size: 1.15rem;
  font-weight: 700;
  color: var(--texto);
  font-variant-numeric: tabular-nums;
}

.valor-actual {
  font-size: 0.95rem;
  font-weight: 600;
  color: var(--suave);
  font-variant-numeric: tabular-nums;
}

.enlace-subasta {
  text-decoration: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 42px;
}

.btn-primario {
  min-height: 44px;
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
  padding: 0.55rem 1rem;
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
  padding: 2.25rem 1.25rem;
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
  .tarjeta-oferta {
    flex-direction: column;
    align-items: stretch;
  }

  .bloque-montos {
    justify-content: space-between;
  }

  .enlace-subasta {
    width: 100%;
  }
}
</style>