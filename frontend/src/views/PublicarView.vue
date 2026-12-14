<script setup>
import { reactive, ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { obtenerCategorias, enviarSolicitud } from '../services/subastas'
import { validarSolicitud, validarImagen, DURACIONES } from '../services/validacionSolicitud'
import { erroresDeServidor } from '../services/validacion'

const router = useRouter()

const form = reactive({ title: '', description: '', categoryId: '', startingPrice: '', durationHours: 24, image: null })
const categorias = ref([])
const errores = ref({})
const error = ref('')
const cargando = ref(false)
const enviada = ref(null)
const vistaPrevia = ref('')
const arrastrando = ref(false)

const moneda = new Intl.NumberFormat('es-CO', { style: 'currency', currency: 'COP', maximumFractionDigits: 0 })
const precioLegible = computed(() => (Number(form.startingPrice) > 0 ? moneda.format(Number(form.startingPrice)) : ''))

onMounted(async () => {
  try {
    categorias.value = await obtenerCategorias()
  } catch {
    error.value = 'No pudimos cargar las categorías. Recarga la página.'
  }
})

function liberarVistaPrevia() {
  if (vistaPrevia.value) URL.revokeObjectURL(vistaPrevia.value)
  vistaPrevia.value = ''
}
onBeforeUnmount(liberarVistaPrevia)

function procesarArchivo(archivo, inputElement = null) {
  liberarVistaPrevia()
  const problema = archivo ? validarImagen(archivo) : ''
  if (problema) {
    form.image = null
    errores.value = { ...errores.value, image: problema }
    if (inputElement) inputElement.value = ''
    return
  }
  form.image = archivo
  if (archivo) vistaPrevia.value = URL.createObjectURL(archivo)
  const { image: _quitado, ...resto } = errores.value
  errores.value = resto
}

function elegirImagen(evento) {
  const archivo = evento.target.files?.[0] || null
  procesarArchivo(archivo, evento.target)
}

function alSoltarImagen(evento) {
  arrastrando.value = false
  if (evento.dataTransfer?.files?.length > 1) {
    procesarArchivo(null)
    errores.value.image = 'Elige una sola imagen.'
    return
  }
  const archivo = evento.dataTransfer?.files?.[0] || null
  if (archivo) procesarArchivo(archivo)
}

async function enviar() {
  if (cargando.value) return
  error.value = ''
  errores.value = validarSolicitud(form)
  if (Object.keys(errores.value).length) return

  cargando.value = true
  try {
    enviada.value = await enviarSolicitud({ ...form })
    limpiarFormulario()
  } catch (e) {
    if (e.status === 422) {
      errores.value = erroresDeServidor(e.details)
      if (!Object.keys(errores.value).length) error.value = e.message
    } else if (e.status === 403) {
      error.value = 'Tu cuenta no tiene permiso para publicar artículos.'
    } else if (e.status !== 401) {
      error.value = 'No pudimos enviar la solicitud. Inténtalo de nuevo en unos minutos.'
    }
  } finally {
    cargando.value = false
  }
}

function limpiarFormulario() {
  Object.assign(form, { title: '', description: '', categoryId: '', startingPrice: '', durationHours: 24, image: null })
  liberarVistaPrevia()
  errores.value = {}
}

function otraSolicitud() {
  enviada.value = null
  limpiarFormulario()
}
</script>

<template>
  <section class="tarjeta-formulario">
    <h1>Nueva subasta</h1>
    <p class="subtitulo">Tu subasta quedará privada hasta que un administrador la apruebe.</p>

    <div v-if="enviada" class="exito" role="status">
      <strong>Solicitud enviada a revisión.</strong>
      <p>«{{ enviada.title }}» quedó en estado {{ enviada.status }}: es privada y no aparece en el catálogo hasta que un administrador la apruebe.</p>
      <div class="acciones-exito">
        <button type="button" class="secundario" @click="otraSolicitud">Publicar otro artículo</button>
        <button type="button" @click="router.push({ name: 'mis-subastas' })">Ir a Mis subastas</button>
      </div>
    </div>

    <form v-else novalidate @submit.prevent="enviar">
      <p v-if="error || Object.keys(errores).length" class="error" role="alert">
        {{ error || 'Revisa los campos marcados e inténtalo de nuevo.' }}
      </p>

      <label for="title">Título del artículo</label>
      <input
        id="title"
        v-model="form.title"
        type="text"
        maxlength="120"
        placeholder="Nombre corto y claro del artículo"
        :aria-invalid="!!errores.title"
      />
      <small v-if="errores.title" class="campo-error">{{ errores.title }}</small>

      <label for="categoryId">Categoría</label>
      <select id="categoryId" v-model="form.categoryId" :aria-invalid="!!errores.categoryId">
        <option value="" disabled>Selecciona una categoría</option>
        <option v-for="c in categorias" :key="c.id" :value="c.id">{{ c.name }}</option>
      </select>
      <small v-if="errores.categoryId" class="campo-error">{{ errores.categoryId }}</small>

      <label for="description">Descripción</label>
      <textarea
        id="description"
        v-model="form.description"
        rows="4"
        maxlength="2000"
        placeholder="Estado, medidas y detalles que un comprador debería saber"
        :aria-invalid="!!errores.description"
      ></textarea>
      <small v-if="errores.description" class="campo-error">{{ errores.description }}</small>
      <small v-else class="ayuda">{{ form.description.trim().length }}/2000 (mínimo 20)</small>

      <div class="fila">
        <div class="col">
          <label for="startingPrice">Precio inicial (COP)</label>
          <input
            id="startingPrice"
            v-model="form.startingPrice"
            type="number"
            inputmode="numeric"
            min="1000"
            step="1"
            placeholder="1000"
            :aria-invalid="!!errores.startingPrice"
          />
          <small v-if="errores.startingPrice" class="campo-error">{{ errores.startingPrice }}</small>
          <small v-else-if="precioLegible" class="ayuda">{{ precioLegible }}</small>
        </div>

        <div class="col">
          <span class="etiqueta-grupo" id="grupo-duracion">Duración</span>
          <div class="opciones-duracion" role="radiogroup" aria-labelledby="grupo-duracion">
            <button
              v-for="h in DURACIONES"
              :key="h"
              type="button"
              role="radio"
              class="opcion-hora"
              :class="{ seleccionada: form.durationHours === h }"
              :aria-checked="form.durationHours === h"
              @click="form.durationHours = h"
            >
              <span class="radio-circulo" aria-hidden="true"></span>
              <span>{{ h }} h</span>
            </button>
          </div>
          <small v-if="errores.durationHours" class="campo-error">{{ errores.durationHours }}</small>
          <small v-else class="ayuda">El reloj inicia cuando un administrador aprueba la subasta.</small>
        </div>
      </div>

      <label for="image">Imagen del artículo</label>
      <div
        class="zona-imagen"
        :class="{ arrastrando, invalida: !!errores.image }"
        @dragover.prevent="arrastrando = true"
        @dragleave.prevent="arrastrando = false"
        @drop.prevent="alSoltarImagen"
      >
        <input
          id="image"
          type="file"
          accept="image/jpeg,image/png,image/webp"
          class="input-oculto"
          :aria-invalid="!!errores.image"
          :aria-describedby="errores.image ? 'error-imagen' : undefined"
          @change="elegirImagen"
        />
        <template v-if="vistaPrevia">
          <img :src="vistaPrevia" alt="Vista previa de la imagen del artículo" class="previa" />
          <label for="image" class="btn-elegir">Cambiar imagen</label>
        </template>
        <template v-else>
          <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
            <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M17 8l-5-5-5 5M12 3v12" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
          <strong>Arrastra tu imagen aquí</strong>
          <span class="ayuda">JPG, PNG o WebP · máximo 3 MB · una sola imagen</span>
          <label for="image" class="btn-elegir">Elegir archivo</label>
        </template>
      </div>
      <small id="error-imagen" v-if="errores.image" class="campo-error">{{ errores.image }}</small>

      <div class="pie-formulario">
        <span class="ayuda">ⓘ Tu subasta quedará privada hasta que un administrador la apruebe.</span>
        <div class="acciones">
          <button type="button" class="secundario" :disabled="cargando" @click="router.push({ name: 'catalogo' })">Cancelar</button>
          <button type="submit" :disabled="cargando">{{ cargando ? 'Enviando…' : 'Enviar a revisión' }}</button>
        </div>
      </div>
    </form>
  </section>
</template>

<style scoped>
.tarjeta-formulario {
  max-width: 720px;
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 16px;
  padding: 2rem;
}

form {
  display: flex;
  flex-direction: column;
  gap: 0.45rem;
}

label,
.etiqueta-grupo {
  font-weight: 600;
  margin-top: 0.65rem;
  font-size: 0.875rem;
  color: var(--texto);
}

input,
select,
textarea {
  padding: 0.65rem 0.8rem;
  border: 1px solid var(--borde-campo);
  border-radius: 10px;
  font: inherit;
  background: var(--superficie);
  color: var(--texto);
}

input::placeholder,
textarea::placeholder {
  color: var(--suave);
}

input[aria-invalid='true'],
select[aria-invalid='true'],
textarea[aria-invalid='true'] {
  border-color: var(--error-borde);
}

.fila {
  display: flex;
  gap: 1.25rem;
  flex-wrap: wrap;
}

.col {
  flex: 1;
  min-width: 220px;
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
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.4rem;
  padding: 0.55rem 0.6rem;
  border: 1px solid var(--borde-campo);
  border-radius: 10px;
  background: var(--superficie);
  color: var(--texto);
  font: inherit;
  font-size: 0.92rem;
  font-weight: 500;
  cursor: pointer;
}

.opcion-hora.seleccionada {
  background: var(--menta);
  border-color: var(--primario);
  color: var(--menta-texto);
  font-weight: 600;
}

.radio-circulo {
  width: 14px;
  height: 14px;
  border-radius: 50%;
  border: 2px solid currentColor;
  display: inline-block;
  position: relative;
}

.opcion-hora.seleccionada .radio-circulo::after {
  content: '';
  position: absolute;
  inset: 2px;
  border-radius: 50%;
  background: currentColor;
}

.zona-imagen {
  border: 1.5px dashed var(--borde-campo);
  border-radius: 12px;
  padding: 1.5rem 1rem;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 0.4rem;
  color: var(--texto);
  background: var(--fondo);
}

.zona-imagen.arrastrando {
  border-color: var(--primario);
  background: var(--menta);
}

.zona-imagen:focus-within {
  outline: 3px solid currentColor;
  outline-offset: 4px;
}

.zona-imagen.invalida {
  border-color: var(--error-borde);
}

.input-oculto {
  position: absolute;
  width: 1px;
  height: 1px;
  opacity: 0;
  pointer-events: none;
}

.btn-elegir {
  margin-top: 0.35rem;
  display: inline-flex;
  align-items: center;
  min-height: 38px;
  padding: 0.45rem 1rem;
  border-radius: 8px;
  background: var(--menta);
  color: var(--menta-texto);
  font-weight: 600;
  cursor: pointer;
}

.previa {
  max-width: 240px;
  max-height: 180px;
  object-fit: cover;
  border-radius: 10px;
  border: 1px solid var(--borde);
}

.pie-formulario {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 1rem;
  flex-wrap: wrap;
  margin-top: 1.25rem;
}

.acciones,
.acciones-exito {
  display: flex;
  gap: 0.75rem;
  flex-wrap: wrap;
}

button[type='submit'],
.acciones-exito button {
  padding: 0.7rem 1.25rem;
  border: 0;
  border-radius: 10px;
  background: var(--primario);
  color: var(--primario-texto);
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}

button.secundario {
  padding: 0.7rem 1.25rem;
  border: 0;
  border-radius: 10px;
  background: var(--menta);
  color: var(--menta-texto);
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}

button:disabled {
  opacity: 0.6;
  cursor: wait;
}

.error {
  background: var(--error-fondo);
  color: var(--error-texto);
  border: 1px solid var(--error-borde);
  border-radius: 10px;
  padding: 0.75rem 0.9rem;
}

.exito {
  background: var(--menta);
  color: var(--menta-texto);
  border-radius: 12px;
  padding: 1.25rem;
}

.campo-error {
  color: var(--error-texto);
  font-size: 0.82rem;
}

.ayuda {
  color: var(--suave);
  font-size: 0.82rem;
}
</style>