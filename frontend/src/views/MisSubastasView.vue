<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { obtenerMisSolicitudes } from '../services/subastas'

const router = useRouter()

const solicitudes = ref([])
const filtroEstado = ref('TODAS')
const cargando = ref(true)
const error = ref('')

const moneda = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0,
})

const ETIQUETAS_ESTADO = {
  PENDIENTE_REVISION: { texto: 'Pendiente de revisión', clase: 'estado-pendiente' },
  ACTIVA: { texto: 'Activa', clase: 'estado-activa' },
  RECHAZADA: { texto: 'Rechazada', clase: 'estado-rechazada' },
  FINALIZADA: { texto: 'Finalizada', clase: 'estado-finalizada' },
}

const solicitudesFiltradas = computed(() => {
  if (filtroEstado.value === 'TODAS') return solicitudes.value
  return solicitudes.value.filter((s) => s.status === filtroEstado.value)
})

const conteos = computed(() => ({
  TODAS: solicitudes.value.length,
  PENDIENTE_REVISION: solicitudes.value.filter((s) => s.status === 'PENDIENTE_REVISION').length,
  ACTIVA: solicitudes.value.filter((s) => s.status === 'ACTIVA').length,
  RECHAZADA: solicitudes.value.filter((s) => s.status === 'RECHAZADA').length,
}))

function infoEstado(status) {
  return ETIQUETAS_ESTADO[status] || { texto: status || 'Desconocido', clase: 'estado-finalizada' }
}

function formatearFechaCorta(iso) {
  if (!iso) return ''
  const fecha = new Date(iso)
  if (Number.isNaN(fecha.getTime())) return ''
  return fecha.toLocaleDateString('es-CO', {
    day: 'numeric',
    month: 'short',
    hour: 'numeric',
    minute: '2-digit',
  })
}

function formatearSoloDia(iso) {
  if (!iso) return ''
  const fecha = new Date(iso)
  if (Number.isNaN(fecha.getTime())) return ''
  return fecha.toLocaleDateString('es-CO', {
    day: 'numeric',
    month: 'short',
  })
}

async function cargarSolicitudes() {
  cargando.value = true
  error.value = ''
  try {
    const respuesta = await obtenerMisSolicitudes()
    solicitudes.value = Array.isArray(respuesta) ? respuesta : respuesta?.items || []
  } catch (e) {
    if (e.status === 403) {
      error.value = 'No tienes permiso para acceder a esta sección.'
    } else if (e.status !== 401) {
      error.value = 'No pudimos cargar tus subastas. Revisa tu conexión e inténtalo de nuevo.'
    }
  } finally {
    cargando.value = false
  }
}

onMounted(cargarSolicitudes)
</script>

<template>
  <section class="contenedor-mis-subastas">
    <header class="encabezado">
      <div>
        <h1>Mis subastas</h1>
        <p class="subtitulo">Consulta el estado de tus solicitudes enviadas a moderación.</p>
      </div>
      <button type="button" class="btn-primario" @click="router.push({ name: 'publicar' })">
        Nueva subasta
      </button>
    </header>

    <nav class="filtros" aria-label="Filtrar solicitudes por estado">
      <button
        type="button"
        class="chip"
        :class="{ activo: filtroEstado === 'TODAS' }"
        @click="filtroEstado = 'TODAS'"
      >
        Todas ({{ conteos.TODAS }})
      </button>
      <button
        type="button"
        class="chip"
        :class="{ activo: filtroEstado === 'PENDIENTE_REVISION' }"
        @click="filtroEstado = 'PENDIENTE_REVISION'"
      >
        Pendientes ({{ conteos.PENDIENTE_REVISION }})
      </button>
      <button
        type="button"
        class="chip"
        :class="{ activo: filtroEstado === 'ACTIVA' }"
        @click="filtroEstado = 'ACTIVA'"
      >
        Activas ({{ conteos.ACTIVA }})
      </button>
      <button
        type="button"
        class="chip"
        :class="{ activo: filtroEstado === 'RECHAZADA' }"
        @click="filtroEstado = 'RECHAZADA'"
      >
        Rechazadas ({{ conteos.RECHAZADA }})
      </button>
    </nav>

    <div v-if="error" class="estado-caja error-caja" role="alert">
      <p>{{ error }}</p>
      <button type="button" class="btn-secundario" @click="cargarSolicitudes">Reintentar</button>
    </div>

    <div v-else-if="cargando" class="estado-caja" role="status">
      <p>Cargando…</p>
    </div>

    <div v-else-if="!solicitudes.length" class="estado-caja">
      <h2>Aún no tienes subastas</h2>
      <p>Cuando publiques un artículo aparecerá aquí con su estado.</p>
      <button type="button" class="btn-primario" @click="router.push({ name: 'publicar' })">
        Crear subasta
      </button>
    </div>

    <div v-else-if="!solicitudesFiltradas.length" class="estado-caja">
      <p>No tienes subastas en este estado.</p>
    </div>

    <ul v-else class="lista-solicitudes">
      <li v-for="item in solicitudesFiltradas" :key="item.id" class="tarjeta">
        <div class="tarjeta-cuerpo">
          <!-- Miniatura de imagen del mockup -->
          <div class="miniatura" aria-hidden="true">
            <img v-if="item.imageUrl" :src="item.imageUrl" :alt="item.title" />
            <svg v-else width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <rect x="3" y="3" width="18" height="18" rx="3" />
              <circle cx="8.5" cy="8.5" r="1.5" />
              <path d="M21 15l-5-5L5 21" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </div>

          <div class="info-principal">
            <div class="tarjeta-cabecera">
              <h2>{{ item.title }}</h2>
              <span class="insignia" :class="infoEstado(item.status).clase">
                {{ infoEstado(item.status).texto }}
              </span>
            </div>

            <p class="metadatos">
              <span>{{ item.categoryName || item.category?.name || 'General' }}</span>
              <span>·</span>
              <span>Precio inicial {{ moneda.format(Number(item.startingPrice || 0)) }} COP</span>
              <span>·</span>
              <span>{{ item.durationHours }} h</span>
            </p>

            <!-- Mensajes contextuales según estado (Mockup Sprint 2) -->
            <p v-if="item.status === 'ACTIVA'" class="detalle-estado">
              <span v-if="item.endsAt">Termina el {{ formatearFechaCorta(item.endsAt) }} · </span>
              <span class="nota-suave">Una subasta activa ya no se puede editar.</span>
            </p>

            <p v-else-if="item.status === 'PENDIENTE_REVISION'" class="detalle-estado nota-suave">
              Enviada el {{ formatearSoloDia(item.createdAt) }} esperando revisión de un administrador.
            </p>

            <p v-else-if="item.status === 'RECHAZADA'" class="detalle-estado nota-suave">
              Ronda {{ item.reviewRound || 1 }} de 2 ·
              {{ (item.reviewRound || 1) < 2 ? 'Te queda 1 reenvío' : 'Sin reenvíos restantes' }}
            </p>
          </div>
        </div>

        <!-- Bloque de motivo del rechazo (Mockup Sprint 2) -->
        <div v-if="item.status === 'RECHAZADA'" class="motivo-rechazo" role="note">
          <strong>Motivo del rechazo</strong>
          <p>{{ item.rejectionReason || item.reason || 'El administrador rechazó la solicitud sin especificar detalles adicionales.' }}</p>
        </div>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.contenedor-mis-subastas {
  max-width: 880px;
}

.encabezado {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 1rem;
  flex-wrap: wrap;
  margin-bottom: 1.25rem;
}

.filtros {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
  margin-bottom: 1.25rem;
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

.lista-solicitudes {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 1rem;
}

.tarjeta {
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 14px;
  padding: 1.25rem;
  display: flex;
  flex-direction: column;
  gap: 0.9rem;
}

.tarjeta-cuerpo {
  display: flex;
  gap: 1rem;
  align-items: flex-start;
}

.miniatura {
  width: 72px;
  height: 72px;
  border-radius: 10px;
  background: var(--menta);
  color: var(--menta-texto);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  overflow: hidden;
}

.miniatura img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.info-principal {
  flex: 1;
  min-width: 0;
}

.tarjeta-cabecera {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 0.75rem;
  flex-wrap: wrap;
}

.tarjeta-cabecera h2 {
  margin: 0;
  font-size: 1.1rem;
  color: var(--texto);
}

.insignia {
  font-size: 0.82rem;
  font-weight: 600;
  padding: 0.25rem 0.75rem;
  border-radius: 999px;
  white-space: nowrap;
}

.estado-activa {
  background: var(--menta);
  color: var(--menta-texto);
}

.estado-pendiente {
  background: var(--ambar-fondo);
  color: var(--ambar-texto);
}

.estado-rechazada {
  background: var(--error-fondo);
  color: var(--error-texto);
  border: 1px solid var(--error-borde);
}

.estado-finalizada {
  background: var(--fondo);
  color: var(--suave);
  border: 1px solid var(--borde);
}

.metadatos {
  margin: 0.35rem 0 0;
  display: flex;
  gap: 0.45rem;
  flex-wrap: wrap;
  font-size: 0.92rem;
  color: var(--suave);
}

.detalle-estado {
  margin: 0.4rem 0 0;
  font-size: 0.9rem;
  color: var(--texto);
}

.nota-suave {
  color: var(--suave);
}

.motivo-rechazo {
  background: var(--error-fondo);
  border: 1px solid var(--error-borde);
  border-radius: 10px;
  padding: 0.85rem 1rem;
  color: var(--error-texto);
  font-size: 0.92rem;
}

.motivo-rechazo p {
  margin: 0.25rem 0 0;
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

.error-caja {
  background: var(--error-fondo);
  border-color: var(--error-borde);
  color: var(--error-texto);
}
</style>