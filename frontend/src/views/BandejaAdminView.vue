<script setup>
import { ref, onMounted } from 'vue'
import { obtenerPendientesAdmin } from '../services/subastas'

const pendientes = ref([])
const seleccionada = ref(null)
const cargando = ref(true)
const error = ref('')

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

function abrirDetalle(item) {
  seleccionada.value = item
}

function volverABandeja() {
  seleccionada.value = null
}

async function cargarBandeja() {
  cargando.value = true
  error.value = ''
  try {
    const respuesta = await obtenerPendientesAdmin()
    const lista = Array.isArray(respuesta) ? respuesta : respuesta?.items || []
    pendientes.value = lista.filter((s) => !s.status || s.status === 'PENDIENTE_REVISION')
  } catch (e) {
    if (e.status === 403) {
      error.value = 'No tienes permiso para acceder a esta sección.'
    } else if (e.status !== 401) {
      error.value = 'No pudimos cargar la bandeja. Revisa tu conexión e inténtalo de nuevo.'
    }
  } finally {
    cargando.value = false
  }
}

onMounted(cargarBandeja)
</script>

<template>
  <section class="contenedor-admin">
    <!-- Vista preliminar completa de una solicitud pendiente (Mockup "Revisar solicitud") -->
    <template v-if="seleccionada">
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
            v-if="seleccionada.imageUrl"
            :src="seleccionada.imageUrl"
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

        <p class="nota-aprobacion">
          Al aprobar, la subasta pasa a <strong>Activa</strong> y el reloj de {{ seleccionada.durationHours }} h empieza en ese momento.
        </p>
      </div>
    </template>

    <!-- Listado principal de la bandeja de revisión (Mockup "Bandeja de revisión") -->
    <template v-else>
      <header class="encabezado-bandeja">
        <div>
          <h1>Bandeja de revisión</h1>
          <p class="subtitulo">Solicitudes privadas pendientes de moderación antes de publicarse en el catálogo.</p>
        </div>
        <button type="button" class="btn-secundario" :disabled="cargando" @click="cargarBandeja">
          Actualizar
        </button>
      </header>

      <div v-if="error" class="estado-caja error-caja" role="alert">
        <p>{{ error }}</p>
        <button type="button" class="btn-secundario" @click="cargarBandeja">Reintentar</button>
      </div>

      <div v-else-if="cargando" class="estado-caja" role="status">
        <p>Cargando…</p>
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
                      <img v-if="item.imageUrl" :src="item.imageUrl" :alt="item.title" />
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

/* Vista preliminar de solicitud */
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

.nota-aprobacion {
  grid-column: 1 / -1;
  margin: 0.5rem 0 0;
  padding-top: 1rem;
  border-top: 1px solid var(--borde);
  font-size: 0.9rem;
  color: var(--suave);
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

@media (max-width: 720px) {
  .tarjeta-detalle {
    grid-template-columns: 1fr;
  }
}
</style>