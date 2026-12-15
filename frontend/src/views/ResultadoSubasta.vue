<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { usarMock } from '../services/auth'
import { obtenerDetallePublico } from '../services/subastas'
import { obtenerHistorialOfertas } from '../services/pujas'

const props = defineProps({
  id: { type: [String, Number], required: true },
})

const router = useRouter()

const cargando = ref(true)
const error = ref('')
const resultado = ref(null)

const moneda = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0,
})

const hayGanador = computed(() => Boolean(resultado.value?.ganador))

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

async function obtenerResultadoMock(idSubasta) {
  const [detalle, respuestaHistorial] = await Promise.all([
    obtenerDetallePublico(idSubasta),
    obtenerHistorialOfertas(idSubasta).catch(() => ({ history: [] })),
  ])

  const historial = Array.isArray(respuestaHistorial)
    ? respuestaHistorial
    : (respuestaHistorial?.history || [])

  const estaFinalizada =
    detalle.status === 'FINALIZADA' ||
    (detalle.endsAt && new Date(detalle.endsAt).getTime() <= Date.now())

  if (!estaFinalizada) {
    return { activa: true, titulo: detalle.title }
  }

  const totalPujas = Math.max(
    historial.length,
    Number(respuestaHistorial?.bidsCount ?? detalle.bidsCount ?? 0)
  )
  const ofertaLider = historial[0]
  const tieneGanadorMock = Boolean(ofertaLider) || totalPujas > 0

  return {
    id: detalle.id,
    titulo: detalle.title,
    estado: 'FINALIZADA',
    totalPujas,
    startingPrice: detalle.startingPrice,
    endsAt: detalle.endsAt,
    ganador: tieneGanadorMock
      ? {
          alias: ofertaLider?.alias || `Postor #${Math.max(1, totalPujas)}`,
          importe: Number(ofertaLider?.amount ?? detalle.currentPrice ?? 0),
        }
      : null,
  }
}

async function obtenerResultadoReal(idSubasta) {
  const resp = await fetch(`/api/v1/auctions/${encodeURIComponent(idSubasta)}/result`)
  if (resp.status === 404) {
    throw new Error('Esta subasta no existe o aún no está disponible.')
  }
  if (resp.status === 409) {
    return { activa: true }
  }
  if (!resp.ok) {
    throw new Error('No pudimos cargar el resultado. Inténtalo de nuevo.')
  }
  return resp.json()
}

let generacion = 0

async function cargar() {
  const turno = ++generacion
  cargando.value = true
  error.value = ''
  resultado.value = null

  try {
    const respuesta = usarMock
      ? await obtenerResultadoMock(props.id)
      : await obtenerResultadoReal(props.id)
    if (turno === generacion) resultado.value = respuesta
  } catch (e) {
    if (turno !== generacion) return
    error.value = e?.message || 'No pudimos cargar el resultado.'
  } finally {
    if (turno === generacion) cargando.value = false
  }
}

watch(() => props.id, cargar, { immediate: true })
onBeforeUnmount(() => { generacion++ })
</script>

<template>
  <section class="resultado" aria-live="polite">
    <button type="button" class="btn-volver" @click="router.push({ name: 'catalogo' })">
      &lt; Volver al catálogo
    </button>

    <div v-if="cargando" class="estado-caja" role="status">
      <p>Cargando resultado…</p>
    </div>

    <div v-else-if="error" class="estado-caja estado-error" role="alert">
      <p>{{ error }}</p>
      <div class="acciones">
        <button type="button" class="btn-primario" @click="cargar">Reintentar</button>
      </div>
    </div>

    <div v-else-if="resultado?.activa" class="estado-caja" data-testid="activa">
      <h1>{{ resultado.titulo || 'Resultado de subasta' }}</h1>
      <p>El resultado aún no está disponible.</p>
      <p class="detalle">Si el plazo ya terminó, falta confirmar el cierre de la subasta.</p>
      <div class="acciones">
        <button type="button" class="btn-primario" @click="cargar">Comprobar resultado</button>
        <button
          type="button"
          class="btn-primario"
          @click="router.push({ name: 'detalle-subasta', params: { id: props.id } })"
        >
          Ver detalle
        </button>
      </div>
    </div>

    <article
      v-else-if="resultado"
      class="tarjeta"
      :class="{ 'tarjeta-vacia': !hayGanador }"
    >
      <span class="insignia-estado">Finalizada</span>
      <h1 class="titulo">{{ resultado.titulo }}</h1>
      <p v-if="resultado.endsAt" class="meta">
        Cerró el {{ formatearFechaHora(resultado.endsAt) }}
      </p>

      <div v-if="hayGanador" class="ganador" data-testid="ganador">
        <p class="etiqueta">Ganador</p>
        <p class="alias">{{ resultado.ganador.alias }}</p>
        <p class="importe">{{ moneda.format(Number(resultado.ganador.importe || 0)) }} COP</p>
        <p class="detalle">
          {{ resultado.totalPujas }} {{ resultado.totalPujas === 1 ? 'puja registrada' : 'pujas registradas' }}
        </p>
      </div>

      <div v-else class="sin-ofertas" data-testid="sin-ofertas">
        <p class="alias">Sin ofertas</p>
        <p class="detalle">Esta subasta terminó sin ofertas. No hay ganador.</p>
      </div>
    </article>
  </section>
</template>

<style scoped>
.resultado {
  max-width: 42rem;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 1rem;
}

.btn-volver {
  align-self: flex-start;
  min-height: 44px;
  border: 0;
  background: transparent;
  color: var(--enlace);
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}

.tarjeta,
.estado-caja {
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 14px;
  padding: 1.5rem;
  color: var(--texto);
}

.tarjeta-vacia {
  border-style: dashed;
}

.insignia-estado {
  display: inline-block;
  padding: 0.25rem 0.75rem;
  border-radius: 999px;
  font-size: 0.8rem;
  font-weight: 700;
  background: var(--fondo);
  color: var(--suave);
  border: 1px solid var(--borde);
}

.titulo {
  margin: 0.75rem 0 0;
  font-size: clamp(1.35rem, 4.5vw, 1.85rem);
  line-height: 1.25;
}

.meta,
.detalle,
.etiqueta {
  margin: 0.35rem 0 0;
  color: var(--suave);
  font-size: 0.95rem;
}

.ganador,
.sin-ofertas {
  margin-top: 1.25rem;
  padding-top: 1rem;
  border-top: 1px solid var(--borde);
}

.alias {
  margin: 0.25rem 0 0;
  font-size: 1.35rem;
  font-weight: 700;
  overflow-wrap: anywhere;
}

.importe {
  margin: 0.35rem 0 0;
  font-size: clamp(1.65rem, 7vw, 2.35rem);
  font-weight: 700;
  color: var(--enlace);
  font-variant-numeric: tabular-nums;
}

.estado-caja {
  text-align: center;
}

.estado-error {
  background: var(--error-fondo);
  border-color: var(--error-borde);
  color: var(--error-texto);
}

.acciones {
  margin-top: 1rem;
  display: flex;
  justify-content: center;
  gap: 0.75rem;
  flex-wrap: wrap;
}

.btn-primario {
  min-height: 44px;
  padding: 0.65rem 1.25rem;
  border: 0;
  border-radius: 10px;
  background: var(--primario);
  color: var(--primario-texto);
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}

button:focus-visible {
  outline: 2px solid var(--enlace);
  outline-offset: 2px;
}
</style>
