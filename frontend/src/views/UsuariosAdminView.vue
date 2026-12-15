<script setup>
import { ref, computed, onMounted } from 'vue'
import { sesion } from '../stores/sesion'
import { obtenerUsuariosAdmin } from '../services/auth'

const usuarios = ref([])
const pagina = ref(1)
const totalPaginas = ref(1)
const totalItems = ref(0)
const TAMANO_PAGINA = 5

const cargando = ref(true)
const error = ref('')

const esAdmin = computed(() => sesion.usuario?.role === 'ADMIN')

function formatearFechaCorta(iso) {
  if (!iso) return '—'
  const fecha = new Date(iso)
  if (Number.isNaN(fecha.getTime())) return '—'
  return fecha.toLocaleDateString('es-CO', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
}

let generacionUsuarios = 0
async function cargarUsuarios(nuevaPagina = pagina.value) {
  const generacion = ++generacionUsuarios
  cargando.value = true
  error.value = ''
  pagina.value = nuevaPagina

  if (!esAdmin.value) {
    error.value = 'No tienes permiso para acceder al listado de usuarios.'
    cargando.value = false
    return
  }

  try {
    const res = await obtenerUsuariosAdmin({
      page: pagina.value,
      size: TAMANO_PAGINA,
    })
    if (generacion !== generacionUsuarios) return
    usuarios.value = Array.isArray(res?.items) ? res.items : []
    pagina.value = res?.page || pagina.value
    totalPaginas.value = res?.totalPages || 1
    totalItems.value = res?.totalItems ?? usuarios.value.length
  } catch (e) {
    if (generacion !== generacionUsuarios) return
    if (e.status === 403) {
      error.value = 'No tienes permiso para acceder al listado de usuarios.'
    } else if (e.status !== 401) {
      error.value = 'No pudimos cargar los usuarios. Revisa tu conexión e inténtalo de nuevo.'
    }
  } finally {
    if (generacion === generacionUsuarios) cargando.value = false
  }
}

onMounted(() => cargarUsuarios(1))
</script>

<template>
  <section class="contenedor-usuarios-admin">
    <header class="encabezado-usuarios">
      <div>
        <h1>Usuarios registrados</h1>
        <p class="subtitulo">Consulta paginada de cuentas del sistema con información básica de auditoría.</p>
      </div>
      <button v-if="esAdmin" type="button" class="btn-secundario" :disabled="cargando" @click="cargarUsuarios(pagina)">
        Actualizar
      </button>
    </header>

    <div v-if="error" class="estado-caja error-caja" role="alert">
      <p>{{ error }}</p>
      <button v-if="esAdmin" type="button" class="btn-secundario" @click="cargarUsuarios(pagina)">Reintentar</button>
    </div>

    <div v-else-if="cargando" class="estado-caja" role="status">
      <p>Cargando usuarios…</p>
    </div>

    <div v-else-if="!usuarios.length" class="estado-caja">
      <h2>No hay usuarios para mostrar</h2>
      <p>Cuando existan cuentas registradas aparecerán en este listado.</p>
    </div>

    <div v-else class="tarjeta-tabla">
      <div class="tabla-responsive">
        <table class="tabla-usuarios">
          <thead>
            <tr>
              <th>ID</th>
              <th>Nombre</th>
              <th>Correo electrónico</th>
              <th>Rol</th>
              <th>Estado</th>
              <th>Registro</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="u in usuarios" :key="u.id">
              <td class="texto-suave">#{{ u.id }}</td>
              <td>
                <strong class="nombre-usuario">{{ u.fullName }}</strong>
              </td>
              <td>{{ u.email }}</td>
              <td>
                <span
                  class="insignia-rol"
                  :class="u.role === 'ADMIN' ? 'rol-admin' : 'rol-user'"
                >
                  {{ u.role === 'ADMIN' ? 'Administrador' : 'Usuario' }}
                </span>
              </td>
              <td>
                <span
                  class="insignia-estado"
                  :class="u.status === 'INACTIVO' ? 'estado-inactivo' : 'estado-activo'"
                >
                  {{ u.status === 'INACTIVO' ? 'Inactivo' : 'Activo' }}
                </span>
              </td>
              <td class="texto-suave">{{ formatearFechaCorta(u.createdAt) }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <nav class="paginacion" aria-label="Paginación de usuarios">
        <span class="info-paginacion">
          Página {{ pagina }} de {{ totalPaginas }} · {{ totalItems }} {{ totalItems === 1 ? 'usuario' : 'usuarios' }}
        </span>
        <div class="controles-paginacion">
          <button
            type="button"
            class="btn-pagina"
            :disabled="pagina <= 1 || cargando"
            @click="cargarUsuarios(pagina - 1)"
          >
            Anterior
          </button>
          <button
            type="button"
            class="btn-pagina"
            :disabled="pagina >= totalPaginas || cargando"
            @click="cargarUsuarios(pagina + 1)"
          >
            Siguiente
          </button>
        </div>
      </nav>
    </div>
  </section>
</template>

<style scoped>
.contenedor-usuarios-admin {
  max-width: 980px;
}

.encabezado-usuarios {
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

.tabla-usuarios {
  width: 100%;
  border-collapse: collapse;
  text-align: left;
  font-size: 0.94rem;
}

.tabla-usuarios th {
  padding: 0.9rem 1rem;
  border-bottom: 1px solid var(--borde);
  color: var(--suave);
  font-size: 0.84rem;
  font-weight: 600;
  white-space: nowrap;
}

.tabla-usuarios td {
  padding: 0.95rem 1rem;
  border-bottom: 1px solid var(--borde);
  color: var(--texto);
  vertical-align: middle;
}

.nombre-usuario {
  font-weight: 600;
  color: var(--texto);
}

.texto-suave {
  color: var(--suave);
  font-size: 0.85rem;
  white-space: nowrap;
}

.insignia-rol,
.insignia-estado {
  display: inline-block;
  padding: 0.22rem 0.65rem;
  border-radius: 999px;
  font-size: 0.78rem;
  font-weight: 700;
  white-space: nowrap;
}

.rol-admin {
  background: var(--ambar-fondo);
  color: var(--ambar-texto);
}

.rol-user {
  background: var(--fondo);
  color: var(--texto);
  border: 1px solid var(--borde);
}

.estado-activo {
  background: var(--menta);
  color: var(--menta-texto);
}

.estado-inactivo {
  background: var(--error-fondo);
  color: var(--error-texto);
}

.paginacion {
  padding: 0.9rem 1rem;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 1rem;
  flex-wrap: wrap;
}

.info-paginacion {
  font-size: 0.88rem;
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

.btn-pagina:hover:not(:disabled),
.btn-secundario:hover:not(:disabled) {
  border-color: var(--primario);
}

.btn-pagina:disabled,
.btn-secundario:disabled {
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