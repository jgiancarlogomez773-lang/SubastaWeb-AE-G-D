<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { obtenerMisSolicitudes, obtenerCategorias, editarYReenviarSolicitud, reenviarGuardada, imagenDeRevision } from '../services/subastas'
import { validarSolicitud, DURACIONES } from '../services/validacionSolicitud'
import { erroresDeServidor } from '../services/validacion'

const router = useRouter()

const solicitudes = ref([])
const categorias = ref([])
const filtroEstado = ref('TODAS')
const cargando = ref(true)
const error = ref('')
const avisoExito = ref('')

// Estado para edición y reenvío de una solicitud RECHAZADA (T2-04)
const editandoId = ref(null)
const originalEditando = ref(null)
const formEdicion = reactive({
  title: '',
  description: '',
  categoryId: '',
  startingPrice: '',
  durationHours: 24,
})
const erroresEdicion = ref({})
const errorEdicionGeneral = ref('')
const guardandoEdicion = ref(false)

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

function iniciarEdicion(item) {
  avisoExito.value = ''
  errorEdicionGeneral.value = ''
  erroresEdicion.value = {}

  editandoId.value = item.id
  originalEditando.value = {
    title: item.title || '',
    description: item.description || '',
    categoryId: Number(item.categoryId || item.category?.id || ''),
    startingPrice: Number(item.startingPrice || 0),
    durationHours: Number(item.durationHours || 24),
  }

  Object.assign(formEdicion, {
    ...originalEditando.value,
    image: null,
    contentVersion: item.contentVersion,
  })
}

function cancelarEdicion() {
  editandoId.value = null
  originalEditando.value = null
  erroresEdicion.value = {}
  errorEdicionGeneral.value = ''
}

function huboCambios() {
  if (!originalEditando.value) return false
  return (
    !!formEdicion.image ||
    formEdicion.title.trim() !== originalEditando.value.title.trim() ||
    formEdicion.description.trim() !== originalEditando.value.description.trim() ||
    Number(formEdicion.categoryId) !== Number(originalEditando.value.categoryId) ||
    Number(formEdicion.startingPrice) !== Number(originalEditando.value.startingPrice) ||
    Number(formEdicion.durationHours) !== Number(originalEditando.value.durationHours)
  )
}

async function guardarYReenviar(id) {
  if (guardandoEdicion.value) return
  errorEdicionGeneral.value = ''
  erroresEdicion.value = validarSolicitud(formEdicion, { imagenOpcional: true })
  if (Object.keys(erroresEdicion.value).length) return

  const item = solicitudes.value.find(s => s.id === id)
  const soloReenvio = !huboCambios() && item?.canResubmit
  if (!huboCambios() && !soloReenvio) {
    errorEdicionGeneral.value = 'Haz al menos un cambio antes de reenviar tu solicitud.'
    return
  }

  guardandoEdicion.value = true
  try {
    const actualizada = soloReenvio
      ? await reenviarGuardada(id, item.contentVersion)
      : await editarYReenviarSolicitud(id, { ...formEdicion })
    const idx = solicitudes.value.findIndex((s) => s.id === id)
    if (idx !== -1) {
      solicitudes.value[idx] = { ...solicitudes.value[idx], ...actualizada }
    }
    avisoExito.value = `«${actualizada.title}» fue corregida y reenviada a revisión (Ronda ${actualizada.reviewRound || 2}).`
    cancelarEdicion()
  } catch (e) {
    if (e.guardada?.canResubmit && item) {
      Object.assign(item, e.guardada, { rejectionReason: item.rejectionReason })
      iniciarEdicion(item)
      errorEdicionGeneral.value = 'Se guardaron los cambios. No se confirmó el reenvío. Revisa el estado antes de intentarlo de nuevo.'
    } else if (e.status === 422) {
      erroresEdicion.value = erroresDeServidor(e.details)
      if (!Object.keys(erroresEdicion.value).length) errorEdicionGeneral.value = e.message
    } else if (e.status === 409) {
      errorEdicionGeneral.value = e.message || 'Haz al menos un cambio antes de reenviar tu solicitud.'
    } else if (e.status === 403) {
      errorEdicionGeneral.value = 'No tienes permiso para editar esta solicitud.'
    } else if (e.status !== 401) {
      errorEdicionGeneral.value = 'No pudimos reenviar la solicitud. Inténtalo de nuevo.'
    }
  } finally {
    guardandoEdicion.value = false
  }
}

async function cargarDatos() {
  cargando.value = true
  error.value = ''
  try {
    const [lista, cats] = await Promise.all([
      obtenerMisSolicitudes(),
      obtenerCategorias().catch(() => []),
    ])
    solicitudes.value = Array.isArray(lista) ? lista : lista?.items || []
    categorias.value = Array.isArray(cats) ? cats : []
  } catch (e) {
    if (e.status === 403) {
      error.value = 'No tienes permiso para ver esta página.'
    } else if (e.status !== 401) {
      error.value = 'No pudimos cargar tus subastas. Revisa tu conexión e inténtalo de nuevo.'
    }
  } finally {
    cargando.value = false
  }
}

onMounted(cargarDatos)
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

    <p v-if="avisoExito" class="exito" role="status">{{ avisoExito }}</p>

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
      <button type="button" class="btn-secundario" @click="cargarDatos">Reintentar</button>
    </div>

    <div v-else-if="cargando" class="estado-caja" role="status">
        <p>Cargando tus subastas…</p>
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
          <div class="miniatura" aria-hidden="true">
            <img :key="item.contentVersion" v-if="item.imageUrl" @error="item.imageUrl = null" :src="imagenDeRevision(item)" :alt="item.title" />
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

            <p v-if="item.status === 'ACTIVA'" class="detalle-estado">
              <span v-if="item.endsAt">Termina el {{ formatearFechaCorta(item.endsAt) }} · </span>
              <span class="nota-suave">Una subasta activa ya no se puede editar.</span>
            </p>

            <p v-else-if="item.status === 'PENDIENTE_REVISION'" class="detalle-estado nota-suave">
              <span v-if="(item.reviewRound || 1) > 1">Ronda {{ item.reviewRound }} (reenviada) · </span>
              Enviada el {{ formatearSoloDia(item.createdAt) }} esperando revisión de un administrador.
            </p>

            <p v-else-if="item.status === 'RECHAZADA'" class="detalle-estado nota-suave">
              Ronda {{ item.reviewRound || 1 }}
            </p>
          </div>
        </div>

        <!-- Bloque de rechazo + botón Editar y reenviar (T2-04) -->
        <template v-if="item.status === 'RECHAZADA'">
          <div class="motivo-rechazo" role="note">
            <strong>Motivo del rechazo</strong>
            <p>{{ item.rejectionReason || item.reason || 'El administrador rechazó la solicitud sin especificar detalles adicionales.' }}</p>
          </div>

          <div v-if="editandoId !== item.id" class="acciones-tarjeta">
            <button type="button" class="btn-primario" @click="iniciarEdicion(item)">
              {{ item.canResubmit ? 'Revisar cambios guardados y reenviar' : 'Editar y reenviar' }}
            </button>
          </div>

          <!-- Formulario inline para editar y reenviar (T2-04) -->
          <form
            v-if="editandoId === item.id"
            class="form-edicion"
            novalidate
            @submit.prevent="guardarYReenviar(item.id)"
          >
            <h3>Corregir y reenviar solicitud</h3>
            <p v-if="item.canResubmit" class="nota-suave">Hay cambios guardados. Puedes reenviarlos sin editar de nuevo.</p>

            <p v-if="errorEdicionGeneral || Object.keys(erroresEdicion).length" class="error-inline" role="alert">
              {{ errorEdicionGeneral || 'Revisa los campos marcados e inténtalo de nuevo.' }}
            </p>

            <label :for="`edit-title-${item.id}`">Título del artículo</label>
            <input
              :id="`edit-title-${item.id}`"
              v-model="formEdicion.title"
              type="text"
              maxlength="120"
              :aria-invalid="!!erroresEdicion.title"
            />
            <small v-if="erroresEdicion.title" class="campo-error">{{ erroresEdicion.title }}</small>

            <label :for="`edit-cat-${item.id}`">Categoría</label>
            <select
              :id="`edit-cat-${item.id}`"
              v-model="formEdicion.categoryId"
              :aria-invalid="!!erroresEdicion.categoryId"
            >
              <option value="" disabled>Selecciona una categoría</option>
              <option v-for="c in categorias" :key="c.id" :value="c.id">{{ c.name }}</option>
            </select>
            <small v-if="erroresEdicion.categoryId" class="campo-error">{{ erroresEdicion.categoryId }}</small>

            <label :for="`edit-desc-${item.id}`">Descripción</label>
            <textarea
              :id="`edit-desc-${item.id}`"
              v-model="formEdicion.description"
              rows="4"
              maxlength="2000"
              :aria-invalid="!!erroresEdicion.description"
            ></textarea>
            <small v-if="erroresEdicion.description" class="campo-error">{{ erroresEdicion.description }}</small>
            <small v-else class="nota-suave">{{ formEdicion.description.trim().length }}/2000 (mínimo 20)</small>

            <div class="fila-edicion">
              <div class="col-edicion">
                <label :for="`edit-price-${item.id}`">Precio inicial (COP)</label>
                <input
                  :id="`edit-price-${item.id}`"
                  v-model="formEdicion.startingPrice"
                  type="number"
                  inputmode="numeric"
                  min="1000"
                  step="1"
                  :aria-invalid="!!erroresEdicion.startingPrice"
                />
                <small v-if="erroresEdicion.startingPrice" class="campo-error">{{ erroresEdicion.startingPrice }}</small>
              </div>

              <div class="col-edicion">
                <span class="etiqueta-grupo">Duración</span>
                <div class="opciones-duracion">
                  <button
                    v-for="h in DURACIONES"
                    :key="h"
                    type="button"
                    class="opcion-hora"
                    :class="{ seleccionada: Number(formEdicion.durationHours) === h }"
                    @click="formEdicion.durationHours = h"
                  >
                    {{ h }} h
                  </button>
                </div>
              </div>
            </div>

            <label :for="`edit-image-${item.id}`">Sustituir imagen (opcional)</label>
            <p id="ayuda-imagen" class="nota-suave">JPG, PNG o WebP de hasta 3 MB. Si no eliges otra, se conserva la imagen actual.</p>
            <input
              :id="`edit-image-${item.id}`"
              :key="item.contentVersion"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              :disabled="guardandoEdicion"
              :aria-invalid="!!erroresEdicion.image"
              :aria-describedby="erroresEdicion.image ? 'ayuda-imagen error-imagen' : 'ayuda-imagen'"
              @change="formEdicion.image = $event.target.files[0] || null"
            />
            <small id="error-imagen" v-if="erroresEdicion.image" class="campo-error">{{ erroresEdicion.image }}</small>

            <div class="acciones-tarjeta">
              <button type="button" class="btn-secundario" :disabled="guardandoEdicion" @click="cancelarEdicion">
                Cancelar
              </button>
              <button type="submit" class="btn-primario" :disabled="guardandoEdicion">
                {{ guardandoEdicion ? 'Reenviando…' : (item.canResubmit && !huboCambios() ? 'Reenviar cambios guardados' : 'Guardar y reenviar') }}
              </button>
            </div>
          </form>
        </template>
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

.exito {
  background: var(--menta);
  color: var(--menta-texto);
  border-radius: 10px;
  padding: 0.85rem 1rem;
  margin-bottom: 1rem;
  font-weight: 500;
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
  font-size: 0.85rem;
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

.acciones-tarjeta {
  display: flex;
  justify-content: flex-end;
  gap: 0.75rem;
  flex-wrap: wrap;
}

.form-edicion {
  border-top: 1px solid var(--borde);
  padding-top: 1rem;
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
}

.form-edicion input[type="file"]:focus-visible {
  outline: 3px solid currentColor;
  outline-offset: 3px;
}

.form-edicion h3 {
  margin: 0 0 0.35rem;
  font-size: 1rem;
  color: var(--texto);
}

.form-edicion label,
.etiqueta-grupo {
  font-weight: 600;
  margin-top: 0.45rem;
  font-size: 0.875rem;
  color: var(--texto);
}

.form-edicion input,
.form-edicion select,
.form-edicion textarea {
  padding: 0.65rem 0.8rem;
  border: 1px solid var(--borde-campo);
  border-radius: 10px;
  font: inherit;
  background: var(--superficie);
  color: var(--texto);
}

.fila-edicion {
  display: flex;
  gap: 1rem;
  flex-wrap: wrap;
}

.col-edicion {
  flex: 1;
  min-width: 200px;
  display: flex;
  flex-direction: column;
  gap: 0.4rem;
}

.opciones-duracion {
  display: flex;
  gap: 0.5rem;
}

.opcion-hora {
  flex: 1;
  padding: 0.55rem 0.6rem;
  border: 1px solid var(--borde-campo);
  border-radius: 10px;
  background: var(--superficie);
  color: var(--texto);
  font: inherit;
  font-size: 0.9rem;
  cursor: pointer;
}

.opcion-hora.seleccionada {
  background: var(--menta);
  border-color: var(--primario);
  color: var(--menta-texto);
  font-weight: 600;
}

.previa {
  max-width: 200px;
  border-radius: 10px;
  border: 1px solid var(--borde);
}

.error-inline {
  background: var(--error-fondo);
  border: 1px solid var(--error-borde);
  color: var(--error-texto);
  border-radius: 10px;
  padding: 0.7rem 0.9rem;
  font-size: 0.9rem;
}

.campo-error {
  color: var(--error-texto);
  font-size: 0.82rem;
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

.btn-primario:disabled,
.btn-secundario:disabled {
  opacity: 0.6;
  cursor: wait;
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
