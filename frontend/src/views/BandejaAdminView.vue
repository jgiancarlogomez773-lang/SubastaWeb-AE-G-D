<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { mensajeConflicto } from '../services/moderacion.js'
import { sesion } from '../stores/sesion'
import {
  obtenerPendientesAdmin,
  imagenDeRevision,
  aprobarSolicitudAdmin,
  rechazarSolicitudAdmin,
  obtenerHistorialModeracion,
} from '../services/subastas'

const pendientes = ref([])
const seleccionada = ref(null)
const cargando = ref(true)
const error = ref('')
const avisoBandeja = ref('')
const avisoConflicto = ref('')

// Historial de moderación (T4-07 - solo ADMIN, solo lectura)
const historialModeracion = ref([])
const cargandoHistorial = ref(false)
const errorHistorial = ref('')
let generacionHistorial = 0

// Estado de acciones de moderación (T2-06)
const confirmandoAprobacion = ref(false)
const mostrandoRechazo = ref(false)
const motivoRechazo = ref('')
const errorMotivo = ref('')
const errorAccion = ref('')
const procesandoAccion = ref(false)

const esAdmin = computed(() => sesion.usuario?.role === 'ADMIN')
const longitudMotivo = computed(() => motivoRechazo.value.trim().length)

const moneda = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0,
})

function formatearFechaCorta(iso) {
  if (!iso) return ''
  const fecha = new Date(iso)
  if (Number.isNaN(fecha.getTime())) return ''
  return fecha.toLocaleDateString('es-CO', {
    day: 'numeric',
    month: 'short',
  })
}

function resetearControlesDecision() {
  confirmandoAprobacion.value = false
  mostrandoRechazo.value = false
  motivoRechazo.value = ''
  errorMotivo.value = ''
  errorAccion.value = ''
}

async function cargarHistorial(auctionId) {
  const generacion = ++generacionHistorial
  historialModeracion.value = []
  errorHistorial.value = ''
  if (!esAdmin.value || !auctionId) return

  cargandoHistorial.value = true
  try {
    const datos = await obtenerHistorialModeracion(auctionId)
    if (generacion !== generacionHistorial) return
    historialModeracion.value = datos
  } catch (e) {
    if (generacion !== generacionHistorial) return
    if (e.status === 403) {
      errorHistorial.value = 'No tienes permiso para consultar el historial de moderación.'
    } else if (e.status !== 401) {
      errorHistorial.value = 'No pudimos cargar el historial de moderación.'
    }
  } finally {
    if (generacion === generacionHistorial) cargandoHistorial.value = false
  }
}

function abrirDetalle(item) {
  avisoBandeja.value = ''
  avisoConflicto.value = ''
  resetearControlesDecision()
  seleccionada.value = item
  cargarHistorial(item.id)
}

function volverABandeja() {
  ++generacionHistorial
  cargandoHistorial.value = false
  resetearControlesDecision()
  historialModeracion.value = []
  errorHistorial.value = ''
  seleccionada.value = null
}

function iniciarAprobacion() {
  errorAccion.value = ''
  mostrandoRechazo.value = false
  confirmandoAprobacion.value = true
}

function iniciarRechazo() {
  errorAccion.value = ''
  errorMotivo.value = ''
  confirmandoAprobacion.value = false
  mostrandoRechazo.value = true
}

async function manejarConflicto409(titulo, code) {
  avisoConflicto.value = mensajeConflicto(titulo, code)
  volverABandeja()
  await cargarBandeja()
}

async function confirmarAprobacion() {
  if (!seleccionada.value || procesandoAccion.value) return
  const actual = seleccionada.value
  errorAccion.value = ''
  procesandoAccion.value = true

  try {
    await aprobarSolicitudAdmin(actual.id, actual.contentVersion, actual.reviewRound)
    pendientes.value = pendientes.value.filter((p) => p.id !== actual.id)
    avisoBandeja.value = `La subasta «${actual.title}» fue aprobada y ya está activa en el catálogo.`
    volverABandeja()
  } catch (e) {
    if (e.status === 409) {
      await manejarConflicto409(actual.title, e.code)
    } else if (e.status === 403) {
      errorAccion.value = 'No tienes permiso para moderar solicitudes.'
    } else if (e.status !== 401) {
      errorAccion.value = e.message || 'No pudimos aprobar la subasta. Inténtalo de nuevo.'
    }
  } finally {
    procesandoAccion.value = false
  }
}

async function confirmarRechazo() {
  if (!seleccionada.value || procesandoAccion.value) return
  const actual = seleccionada.value
  errorMotivo.value = ''
  errorAccion.value = ''

  if (longitudMotivo.value < 10 || longitudMotivo.value > 500) {
    errorMotivo.value = 'El motivo debe tener entre 10 y 500 caracteres.'
    return
  }

  procesandoAccion.value = true
  try {
    await rechazarSolicitudAdmin(actual.id, motivoRechazo.value, actual.contentVersion, actual.reviewRound)
    pendientes.value = pendientes.value.filter((p) => p.id !== actual.id)
    avisoBandeja.value = `La solicitud «${actual.title}» fue rechazada y notificada al vendedor.`
    volverABandeja()
  } catch (e) {
    if (e.status === 409) {
      await manejarConflicto409(actual.title, e.code)
    } else if (e.status === 422) {
      errorMotivo.value = 'El motivo debe tener entre 10 y 500 caracteres.'
    } else if (e.status === 403) {
      errorAccion.value = 'No tienes permiso para moderar solicitudes.'
    } else if (e.status !== 401) {
      errorAccion.value = e.message || 'No pudimos rechazar la solicitud. Inténtalo de nuevo.'
    }
  } finally {
    procesandoAccion.value = false
  }
}

async function cargarBandeja() {
  cargando.value = true
  error.value = ''
  if (!esAdmin.value) {
    error.value = 'No tienes permiso para acceder a esta sección.'
    cargando.value = false
    return
  }

  try {
    const respuesta = await obtenerPendientesAdmin()
    const lista = Array.isArray(respuesta) ? respuesta : respuesta?.items || []
    pendientes.value = lista.filter((s) => !s.status || s.status === 'PENDIENTE_REVISION')
  } catch (e) {
    if (e.status === 403) {
      error.value = 'Esta sección es solo para administradores.'
    } else if (e.status !== 401) {
      error.value = 'No pudimos cargar la bandeja. Revisa tu conexión e inténtalo de nuevo.'
    }
  } finally {
    cargando.value = false
  }
}

onMounted(cargarBandeja)
onBeforeUnmount(() => { ++generacionHistorial })
</script>

<template>
  <section class="contenedor-admin">
    <!-- Vista preliminar completa con historial de moderación y acciones Aprobar / Rechazar -->
    <template v-if="seleccionada && esAdmin">
      <button type="button" class="btn-volver" @click="volverABandeja">
        &lt; Volver a la bandeja
      </button>

      <header class="encabezado-detalle">
        <h1>Revisar solicitud</h1>
        <span class="insignia-pendiente">Pendiente de revisión</span>
      </header>

      <div class="tarjeta-detalle">
        <div class="marco-imagen">
          <img
            v-if="seleccionada.imageUrl" @error="seleccionada.imageUrl = null"
            :src="imagenDeRevision(seleccionada)"
            :alt="seleccionada.title"
          />
          <div v-else class="placeholder-imagen" aria-hidden="true">
            <svg width="42" height="42" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6">
              <rect x="3" y="3" width="18" height="18" rx="3" />
              <circle cx="8.5" cy="8.5" r="1.5" />
              <path d="M21 15l-5-5L5 21" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </div>
        </div>

        <dl class="ficha-datos">
          <div class="dato">
            <dt>Título</dt>
            <dd class="valor-destacado">{{ seleccionada.title }}</dd>
          </div>

          <div class="dato">
            <dt>Categoría</dt>
            <dd>{{ seleccionada.categoryName || seleccionada.category?.name || 'General' }}</dd>
          </div>

          <div class="dato">
            <dt>Descripción</dt>
            <dd class="descripcion-detalle">{{ seleccionada.description }}</dd>
          </div>

          <div class="fila-datos">
            <div class="dato">
              <dt>Precio inicial</dt>
              <dd class="valor-destacado">
                {{ moneda.format(Number(seleccionada.startingPrice || 0)) }} COP
              </dd>
            </div>

            <div class="dato">
              <dt>Duración</dt>
              <dd>{{ seleccionada.durationHours }} h</dd>
            </div>
          </div>

          <div class="fila-datos">
            <div class="dato">
              <dt>Vendedor</dt>
              <dd>{{ seleccionada.sellerName || seleccionada.seller?.fullName || 'Usuario registrado' }}</dd>
            </div>

            <div class="dato">
              <dt>Enviada</dt>
              <dd>
                {{ formatearFechaCorta(seleccionada.createdAt) }} ·
                Ronda {{ seleccionada.reviewRound || 1 }}
              </dd>
            </div>
          </div>
        </dl>

        <!-- Historial de moderación en solo lectura (exclusivo ADMIN) -->
        <section
          class="historial-moderacion"
          aria-label="Historial de moderación"
        >
          <div class="encabezado-historial">
            <h2>Historial de moderación</h2>
            <span class="etiqueta-solo-lectura">Solo lectura</span>
          </div>

          <p v-if="cargandoHistorial" class="texto-suave">Cargando historial de rondas…</p>
          <p v-else-if="errorHistorial" class="error-inline" role="alert">{{ errorHistorial }}</p>
          <p v-else-if="!historialModeracion.length" class="texto-suave">
            Sin decisiones previas registradas para esta subasta.
          </p>

          <ul v-else class="lista-rondas">
            <li
              v-for="registro in historialModeracion"
              :key="registro.id || `${registro.reviewRound}-${registro.decidedAt}`"
              class="item-ronda"
            >
              <div class="cabecera-ronda">
                <strong>Ronda {{ registro.reviewRound || 1 }}</strong>
                <span
                  class="insignia-decision"
                  :class="['APROBAR', 'APROBADA'].includes(registro.decision) ? 'decision-aprobada' : 'decision-rechazada'"
                >
                  {{ ['APROBAR', 'APROBADA'].includes(registro.decision) ? 'Aprobada' : 'Rechazada' }}
                </span>
                <span class="texto-suave">
                  {{ formatearFechaCorta(registro.decidedAt || registro.createdAt) }}
                  <template v-if="registro.moderatorName"> · {{ registro.moderatorName }}</template>
                </span>
              </div>
              <p v-if="registro.reason" class="causa-ronda">
                <strong>Causa / motivo:</strong> {{ registro.reason }}
              </p>
              <p v-else class="causa-ronda texto-suave">
                Sin observaciones o motivo adicional registrado.
              </p>
            </li>
          </ul>
        </section>

        <div class="zona-decision">
          <p class="nota-aprobacion">
            Al aprobar, la subasta pasa a <strong>Activa</strong> y el reloj de {{ seleccionada.durationHours }} h empieza en ese momento.
          </p>

          <p v-if="errorAccion" class="error-inline" role="alert">{{ errorAccion }}</p>

          <!-- Panel de confirmación de aprobación -->
          <div v-if="confirmandoAprobacion" class="panel-confirmacion panel-aprobar" role="region" aria-label="Confirmar aprobación">
            <strong>¿Confirmas aprobar y publicar «{{ seleccionada.title }}»?</strong>
            <p>La subasta será visible de inmediato en el catálogo público durante {{ seleccionada.durationHours }} horas.</p>
            <div class="botones-panel">
              <button
                type="button"
                class="btn-secundario"
                :disabled="procesandoAccion"
                @click="confirmandoAprobacion = false"
              >
                Cancelar
              </button>
              <button
                type="button"
                class="btn-primario"
                :disabled="procesandoAccion"
                @click="confirmarAprobacion"
              >
                {{ procesandoAccion ? 'Aprobando…' : 'Confirmar aprobación' }}
              </button>
            </div>
          </div>

          <!-- Panel de rechazo con motivo obligatorio -->
          <form
            v-else-if="mostrandoRechazo"
            class="panel-confirmacion panel-rechazar"
            novalidate
            @submit.prevent="confirmarRechazo"
          >
            <h2>Rechazar solicitud</h2>
            <p class="ayuda-panel">El vendedor verá este motivo y podrá corregir y reenviar.</p>

            <label for="motivo-rechazo">Motivo del rechazo</label>
            <textarea
              id="motivo-rechazo"
              v-model="motivoRechazo"
              rows="4"
              maxlength="500"
              placeholder="Ej.: La foto no muestra el artículo completo. Sube una imagen más clara y vuelve a enviarla."
              :aria-invalid="!!errorMotivo"
            ></textarea>

            <div class="pie-textarea">
              <small v-if="errorMotivo" class="campo-error">{{ errorMotivo }}</small>
              <small v-else class="texto-suave">Entre 10 y 500 caracteres.</small>
              <small class="texto-suave">{{ longitudMotivo }}/500</small>
            </div>

            <div class="botones-panel">
              <button
                type="button"
                class="btn-secundario"
                :disabled="procesandoAccion"
                @click="mostrandoRechazo = false"
              >
                Cancelar
              </button>
              <button
                type="submit"
                class="btn-peligro"
                :disabled="procesandoAccion"
              >
                {{ procesandoAccion ? 'Rechazando…' : 'Confirmar rechazo' }}
              </button>
            </div>
          </form>

          <!-- Botones principales de decisión -->
          <div v-else class="acciones-decision">
            <button type="button" class="btn-rechazar-outline" @click="iniciarRechazo">
              Rechazar
            </button>
            <button type="button" class="btn-primario" @click="iniciarAprobacion">
              Aprobar subasta
            </button>
          </div>
        </div>
      </div>
    </template>

    <!-- Listado principal de la bandeja de revisión -->
    <template v-else>
      <header class="encabezado-bandeja">
        <div>
          <h1>Bandeja de revisión</h1>
          <p class="subtitulo">Solicitudes privadas pendientes de moderación antes de publicarse en el catálogo.</p>
        </div>
        <button v-if="esAdmin" type="button" class="btn-secundario" :disabled="cargando" @click="cargarBandeja">
          Actualizar
        </button>
      </header>

      <p v-if="avisoConflicto" class="aviso-conflicto" role="alert">
        ⓘ {{ avisoConflicto }}
      </p>
      <p v-else-if="avisoBandeja" class="aviso-exito" role="status">
        {{ avisoBandeja }}
      </p>

      <div v-if="error" class="estado-caja error-caja" role="alert">
        <p>{{ error }}</p>
        <button v-if="esAdmin" type="button" class="btn-secundario" @click="cargarBandeja">Reintentar</button>
      </div>

      <div v-else-if="cargando" class="estado-caja" role="status">
        <p>Cargando solicitudes…</p>
      </div>

      <div v-else-if="!pendientes.length" class="estado-caja">
        <h2>No hay solicitudes pendientes</h2>
        <p>Cuando un usuario envíe una subasta aparecerá aquí.</p>
      </div>

      <div v-else class="tarjeta-tabla">
        <div class="tabla-responsive">
          <table class="tabla-bandeja">
            <thead>
              <tr>
                <th>Artículo</th>
                <th>Vendedor</th>
                <th>Precio inicial</th>
                <th>Duración</th>
                <th>Ronda</th>
                <th>Enviada</th>
                <th class="col-accion">Acción</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in pendientes" :key="item.id">
                <td>
                  <div class="celda-articulo">
                    <span class="miniatura-tabla" aria-hidden="true">
                      <img v-if="item.imageUrl" @error="item.imageUrl = null" :src="imagenDeRevision(item)" :alt="item.title" />
                      <svg v-else width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                        <rect x="3" y="3" width="18" height="18" rx="3" />
                        <circle cx="8.5" cy="8.5" r="1.5" />
                        <path d="M21 15l-5-5L5 21" stroke-linecap="round" stroke-linejoin="round" />
                      </svg>
                    </span>
                    <div>
                      <strong class="titulo-articulo">{{ item.title }}</strong>
                      <span class="cat-articulo">{{ item.categoryName || item.category?.name || 'General' }}</span>
                    </div>
                  </div>
                </td>
                <td>{{ item.sellerName || item.seller?.fullName || 'Vendedor' }}</td>
                <td class="precio-celda">{{ moneda.format(Number(item.startingPrice || 0)) }} COP</td>
                <td>{{ item.durationHours }} h</td>
                <td>
                  <span v-if="(item.reviewRound || 1) > 1" class="badge-ronda-reenviada">
                    Ronda {{ item.reviewRound }} reenviada
                  </span>
                  <span v-else class="texto-suave">Ronda 1</span>
                </td>
                <td class="texto-suave">{{ formatearFechaCorta(item.createdAt) }}</td>
                <td class="col-accion">
                  <button type="button" class="btn-revisar" @click="abrirDetalle(item)">
                    Revisar
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <footer class="pie-bandeja">
          {{ pendientes.length }} {{ pendientes.length === 1 ? 'solicitud pendiente' : 'solicitudes pendientes' }}
        </footer>
      </div>
    </template>
  </section>
</template>

<style scoped>
.contenedor-admin {
  max-width: 980px;
}

.encabezado-bandeja {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 1rem;
  flex-wrap: wrap;
  margin-bottom: 1.25rem;
}

.aviso-exito {
  background: var(--menta);
  color: var(--menta-texto);
  border-radius: 10px;
  padding: 0.85rem 1rem;
  margin-bottom: 1rem;
  font-weight: 500;
}

.aviso-conflicto {
  background: var(--ambar-fondo);
  color: var(--ambar-texto);
  border: 1px solid var(--ambar);
  border-radius: 10px;
  padding: 0.85rem 1rem;
  margin-bottom: 1rem;
  font-weight: 500;
}

.tarjeta-tabla {
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 14px;
  overflow: hidden;
}

.tabla-responsive {
  width: 100%;
  overflow-x: auto;
}

.tabla-bandeja {
  width: 100%;
  border-collapse: collapse;
  text-align: left;
  font-size: 0.94rem;
}

.tabla-bandeja th {
  padding: 0.9rem 1rem;
  border-bottom: 1px solid var(--borde);
  color: var(--suave);
  font-size: 0.84rem;
  font-weight: 600;
  white-space: nowrap;
}

.tabla-bandeja td {
  padding: 0.95rem 1rem;
  border-bottom: 1px solid var(--borde);
  color: var(--texto);
  vertical-align: middle;
}

.celda-articulo {
  display: flex;
  align-items: center;
  gap: 0.75rem;
}

.miniatura-tabla {
  width: 42px;
  height: 42px;
  border-radius: 8px;
  background: var(--menta);
  color: var(--menta-texto);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  overflow: hidden;
}

.miniatura-tabla img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.titulo-articulo {
  display: block;
  font-weight: 600;
  color: var(--texto);
}

.cat-articulo {
  display: block;
  font-size: 0.82rem;
  color: var(--suave);
}

.precio-celda {
  font-weight: 600;
  white-space: nowrap;
}

.badge-ronda-reenviada {
  display: inline-block;
  padding: 0.2rem 0.65rem;
  border-radius: 999px;
  background: var(--ambar-fondo);
  color: var(--ambar-texto);
  font-size: 0.8rem;
  font-weight: 600;
  white-space: nowrap;
}

.texto-suave {
  color: var(--suave);
  font-size: 0.85rem;
  white-space: nowrap;
}

.col-accion {
  text-align: right;
}

.btn-revisar {
  padding: 0.45rem 0.95rem;
  border: 0;
  border-radius: 8px;
  background: var(--menta);
  color: var(--menta-texto);
  font: inherit;
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
}

.btn-revisar:hover {
  background: var(--primario);
  color: var(--primario-texto);
}

.pie-bandeja {
  padding: 0.85rem 1rem;
  font-size: 0.85rem;
  color: var(--suave);
}

/* Vista preliminar y decisión */
.btn-volver {
  border: 0;
  background: transparent;
  color: var(--enlace);
  font: inherit;
  font-weight: 600;
  padding: 0.35rem 0;
  margin-bottom: 0.75rem;
  cursor: pointer;
}

.encabezado-detalle {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 1rem;
  flex-wrap: wrap;
  margin-bottom: 1.25rem;
}

.insignia-pendiente {
  padding: 0.3rem 0.85rem;
  border-radius: 999px;
  background: var(--ambar-fondo);
  color: var(--ambar-texto);
  font-size: 0.85rem;
  font-weight: 600;
}

.tarjeta-detalle {
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 16px;
  padding: 1.75rem;
  display: grid;
  grid-template-columns: minmax(220px, 340px) 1fr;
  gap: 1.75rem;
}

.marco-imagen {
  border-radius: 12px;
  background: var(--menta);
  color: var(--menta-texto);
  min-height: 240px;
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

.ficha-datos {
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 0.9rem;
}

.dato dt {
  font-size: 0.82rem;
  color: var(--suave);
  margin-bottom: 0.15rem;
}

.dato dd {
  margin: 0;
  color: var(--texto);
}

.valor-destacado {
  font-size: 1.1rem;
  font-weight: 700;
}

.descripcion-detalle {
  line-height: 1.5;
}

.fila-datos {
  display: flex;
  gap: 2rem;
  flex-wrap: wrap;
}

/* Historial de moderación (solo lectura) */
.historial-moderacion {
  grid-column: 1 / -1;
  padding-top: 1rem;
  border-top: 1px solid var(--borde);
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
}

.encabezado-historial {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 0.75rem;
  flex-wrap: wrap;
}

.encabezado-historial h2 {
  margin: 0;
  font-size: 1.05rem;
}

.etiqueta-solo-lectura {
  font-size: 0.78rem;
  font-weight: 600;
  color: var(--suave);
  background: var(--fondo);
  border: 1px solid var(--borde);
  border-radius: 999px;
  padding: 0.2rem 0.65rem;
}

.lista-rondas {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}

.item-ronda {
  background: var(--fondo);
  border: 1px solid var(--borde);
  border-radius: 10px;
  padding: 0.85rem 1rem;
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
}

.cabecera-ronda {
  display: flex;
  align-items: center;
  gap: 0.6rem;
  flex-wrap: wrap;
}

.insignia-decision {
  font-size: 0.78rem;
  font-weight: 700;
  padding: 0.18rem 0.6rem;
  border-radius: 999px;
}

.decision-aprobada {
  background: var(--menta);
  color: var(--menta-texto);
}

.decision-rechazada {
  background: var(--error-fondo);
  color: var(--error-texto);
}

.causa-ronda {
  margin: 0;
  font-size: 0.9rem;
  line-height: 1.45;
  color: var(--texto);
}

.zona-decision {
  grid-column: 1 / -1;
  padding-top: 1rem;
  border-top: 1px solid var(--borde);
  display: flex;
  flex-direction: column;
  gap: 1rem;
}

.nota-aprobacion {
  margin: 0;
  font-size: 0.9rem;
  color: var(--suave);
}

.acciones-decision,
.botones-panel {
  display: flex;
  justify-content: flex-end;
  gap: 0.75rem;
  flex-wrap: wrap;
}

.panel-confirmacion {
  border-radius: 12px;
  padding: 1.25rem;
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}

.panel-aprobar {
  background: var(--menta);
  color: var(--menta-texto);
  border: 1px solid var(--primario);
}

.panel-aprobar p {
  margin: 0;
  font-size: 0.92rem;
}

.panel-rechazar {
  background: var(--fondo);
  border: 1px solid var(--borde);
}

.panel-rechazar h2 {
  margin: 0;
  font-size: 1.1rem;
}

.ayuda-panel {
  margin: 0;
  font-size: 0.9rem;
  color: var(--suave);
}

.panel-rechazar label {
  font-weight: 600;
  font-size: 0.875rem;
  color: var(--texto);
}

.panel-rechazar textarea {
  padding: 0.65rem 0.8rem;
  border: 1px solid var(--borde-campo);
  border-radius: 10px;
  font: inherit;
  background: var(--superficie);
  color: var(--texto);
}

.panel-rechazar textarea[aria-invalid='true'] {
  border-color: var(--error-borde);
}

.pie-textarea {
  display: flex;
  justify-content: space-between;
  gap: 0.75rem;
}

.campo-error,
.error-inline {
  color: var(--error-texto);
  font-size: 0.84rem;
}

.error-inline {
  background: var(--error-fondo);
  border: 1px solid var(--error-borde);
  border-radius: 10px;
  padding: 0.7rem 0.9rem;
  margin: 0;
}

.btn-primario {
  padding: 0.65rem 1.25rem;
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

.btn-rechazar-outline {
  padding: 0.65rem 1.2rem;
  border: 1px solid var(--error-borde);
  border-radius: 10px;
  background: transparent;
  color: var(--error-texto);
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}

.btn-rechazar-outline:hover {
  background: var(--error-fondo);
}

.btn-peligro {
  padding: 0.65rem 1.25rem;
  border: 0;
  border-radius: 10px;
  background: var(--error-borde);
  color: #ffffff;
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}

button:disabled {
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

@media (max-width: 720px) {
  .tarjeta-detalle {
    grid-template-columns: 1fr;
  }
}
</style>
