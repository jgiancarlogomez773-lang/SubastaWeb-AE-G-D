<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { sesion } from '../stores/sesion'
import { registrarPuja } from '../services/pujas'
import { obtenerMisSolicitudes } from '../services/subastas'
import { usarMock } from '../services/auth'
import { calcularMinimoPuja, esSubastaPropia, montoCop, restante, tipoErrorPuja } from '../services/estadoPujas.js'

const props = defineProps({
  subasta: {
    type: Object,
    required: true,
  },
  desactualizada: Boolean,
  tiempoVencido: {
    type: Boolean,
    default: false,
  },
})

const emit = defineEmits(['actualizar', 'aceptada', 'cerrada', 'privada'])

const route = useRoute()

const montoInput = ref('')
const enviando = ref(false)
const errorValidacion = computed(() => validarMontoLocal(montoCop(montoInput.value)))
const alertaServidor = ref(null)
const ultimoAceptado = ref(null)
// T4-04 (#127, MariA-00001): el recibo no es una nueva entrada.
// Mantener la validación para bloquear el reenvío, incluso si falla la recarga.
const errorVisible = computed(() =>
  alertaServidor.value?.tipo === 'exito' && montoCop(montoInput.value) === ultimoAceptado.value
    ? ''
    : errorValidacion.value
)
const propiedad = ref('pendiente')
const reintento = ref(0)
let contexto = 0

const moneda = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0,
})

const estaFinalizada = computed(
  () => props.subasta?.status === 'FINALIZADA' || Boolean(props.tiempoVencido)
)

const esPropia = computed(() => propiedad.value === 'propia' || alertaServidor.value?.tipo === 'propia')

const tieneSesion = computed(() => Boolean(sesion.usuario))

const tieneOfertas = computed(() => props.subasta.minNextBid > props.subasta.currentPrice)

const montoMinimo = computed(() => calcularMinimoPuja(props.subasta))

const referenciaMinimoTexto = computed(() => {
  if (!tieneOfertas.value && Number(props.subasta?.currentPrice || 0) <= Number(props.subasta?.startingPrice || 0)) {
    return 'precio inicial'
  }
  const inc = montoMinimo.value - props.subasta.currentPrice
  return `oferta líder + ${moneda.format(inc)} COP`
})

const formularioBloqueado = computed(
  () => enviando.value || estaFinalizada.value || esPropia.value || !tieneSesion.value
    || sesion.usuario.role !== 'USER' || propiedad.value !== 'ajena'
    || props.desactualizada || !Number.isFinite(montoMinimo.value)
    || ['permiso', 'sesion'].includes(alertaServidor.value?.tipo)
)

function limpiarMensajes() {
  alertaServidor.value = null
}

function establecerMonto(valor) {
  limpiarMensajes()
  montoInput.value = String(Math.max(0, Math.round(Number(valor) || 0)))
}

function aplicarMinimo() {
  establecerMonto(montoMinimo.value)
}

function sumarIncremento(extra) {
  const baseActual = montoCop(montoInput.value)
  const base = Number.isFinite(baseActual) && baseActual >= montoMinimo.value ? baseActual : montoMinimo.value
  establecerMonto(base + extra)
}

// El importe solo se inicializa al cambiar de subasta o de sesión.
watch(
  [() => props.subasta.id, () => sesion.usuario],
  (_, __, invalidar) => {
    invalidar(() => { contexto++ })
    enviando.value = false
    ultimoAceptado.value = null
    limpiarMensajes()
    montoInput.value = String(montoMinimo.value)
  },
  { immediate: true }
)

watch(
  [() => props.subasta.id, () => sesion.usuario, estaFinalizada, reintento],
  async ([id, usuario, finalizada], _, invalidar) => {
    propiedad.value = 'pendiente'
    if (finalizada || usuario?.role !== 'USER') return
    if (usarMock) {
      propiedad.value = esSubastaPropia(props.subasta, usuario) ? 'propia' : 'ajena'
      return
    }
    // La API filtra por sesión. Conservar solo la pertenencia de esta subasta.
    let vigente = true
    invalidar(() => { vigente = false })
    try {
      const propias = await obtenerMisSolicitudes()
      if (!vigente) return
      if (!Array.isArray(propias) || propias.some(item => item?.id == null)) {
        propiedad.value = 'error'
        return
      }
      propiedad.value = propias.some(item => String(item.id) === String(id)) ? 'propia' : 'ajena'
    } catch {
      if (vigente) propiedad.value = 'error'
    }
  },
  { immediate: true }
)

function validarMontoLocal(valorNumero) {
  if (!Number.isFinite(valorNumero) || valorNumero <= 0) {
    return 'Ingresa un monto válido en pesos colombianos (COP).'
  }
  if (!Number.isInteger(valorNumero)) {
    return 'El monto debe ser un número entero en COP.'
  }
  if (valorNumero < montoMinimo.value) {
    return `Tu oferta debe ser de al menos ${moneda.format(montoMinimo.value)} COP.`
  }
  if (valorNumero === ultimoAceptado.value) {
    return 'Ya registraste este importe. Espera el mínimo actualizado para volver a ofertar.'
  }
  return ''
}

async function manejarEnvio() {
  if (formularioBloqueado.value) return
  if (!(restante(props.subasta) > 0)) {
    emit('actualizar')
    return
  }
  const valorNumero = montoCop(montoInput.value)
  if (validarMontoLocal(valorNumero)) return
  limpiarMensajes()
  const turno = contexto

  enviando.value = true
  try {
    await registrarPuja(props.subasta.id, { amount: valorNumero, subasta: props.subasta })
    if (turno !== contexto) return
    ultimoAceptado.value = valorNumero
    alertaServidor.value = {
      tipo: 'exito',
      texto: `Oferta registrada por ${moneda.format(valorNumero)} COP.`,
    }
    emit('aceptada', valorNumero)
    emit('actualizar')
  } catch (e) {
    if (turno !== contexto) return
    const tipo = tipoErrorPuja(e)
    const mensajes = {
      '422': e.message || 'Revisa el importe de la oferta.',
      '409': e.code === 'BID_BELOW_MINIMUM'
        ? 'El importe ya no alcanza el mínimo vigente. Revisa el precio y el historial antes de volver a ofertar.'
        : 'No se pudo registrar la oferta. Revisa el mínimo actualizado.',
      propia: 'No puedes ofertar en tu propia subasta.',
      permiso: 'Tu cuenta no tiene permiso para ofertar.',
      sesion: 'Tu sesión venció. Vuelve a iniciar sesión.',
      cerrada: 'Esta subasta ya terminó; no se aceptan más ofertas.',
      privada: 'Subasta no disponible.',
      red: 'No pudimos confirmar si tu oferta se registró. Actualiza la subasta antes de volver a intentarlo.',
    }
    alertaServidor.value = { tipo, texto: mensajes[tipo] }
    if (tipo === 'privada' || tipo === 'cerrada') emit(tipo)
    else if (['409', '422', 'red'].includes(tipo)) emit('actualizar')
  } finally {
    if (turno === contexto) enviando.value = false
  }
}
</script>

<template>
  <div class="caja-puja" aria-live="polite">
    <div v-if="alertaServidor?.tipo === 'exito'" class="alerta-estado alerta-exito" role="status">
      <strong>{{ alertaServidor.texto }}</strong>
    </div>
    <div v-if="estaFinalizada" class="alerta-estado alerta-cerrada" role="status">
      <template v-if="subasta.status === 'FINALIZADA'">
        <strong>Subasta finalizada</strong>
        <span>Esta subasta ya terminó; no se aceptan más ofertas.</span>
      </template>
      <template v-else>
        <strong>El plazo terminó. No se aceptan más ofertas.</strong>
        <span>El resultado está pendiente de confirmación.</span>
      </template>
    </div>

    <div v-else-if="!tieneSesion" class="alerta-estado alerta-aviso" role="status">
      <span>
        Debes
        <router-link :to="{ name: 'login', query: { redirect: route.fullPath } }">
          iniciar sesión
        </router-link>
        para enviar una oferta.
      </span>
    </div>

    <div v-else-if="sesion.usuario.role !== 'USER'" class="alerta-estado alerta-aviso">
      Solo las cuentas de comprador pueden ofertar.
    </div>

    <div v-else-if="propiedad === 'pendiente'" role="status">Comprobando si puedes ofertar…</div>
    <div v-else-if="propiedad === 'error'" role="alert">
      No pudimos comprobar si puedes ofertar.
      <button type="button" @click="reintento++">Reintentar</button>
    </div>
    <div v-else-if="esPropia" class="alerta-estado alerta-error" role="alert">
      <strong>No puedes ofertar en tu propia subasta.</strong>
    </div>

    <div v-else-if="alertaServidor && alertaServidor.tipo !== 'exito'" class="alerta-estado alerta-error" role="alert">
      <strong>{{ alertaServidor.texto }}</strong>
    </div>

    <form class="form-puja" @submit.prevent="manejarEnvio" novalidate>
      <label class="etiqueta-campo" for="input-oferta-cop">Tu oferta (COP)</label>

      <div class="fila-input">
        <span class="prefijo-cop" aria-hidden="true">$</span>
        <input
          id="input-oferta-cop"
          v-model="montoInput"
          type="text"
          inputmode="numeric"
          :aria-describedby="errorVisible ? 'minimo-cop error-cop' : 'minimo-cop'"
          :disabled="formularioBloqueado"
          :aria-invalid="Boolean(errorVisible || alertaServidor?.tipo === '422' || alertaServidor?.tipo === '409')"
          class="campo-oferta"
          @input="limpiarMensajes"
        />
      </div>

      <p id="minimo-cop" class="ayuda-minimo">
        Mínimo <strong>{{ moneda.format(montoMinimo) }} COP</strong> ({{ referenciaMinimoTexto }}).
      </p>

      <p v-if="errorVisible" id="error-cop" class="mensaje-validacion" role="alert">
        {{ errorVisible }}
      </p>

      <div class="atajos-incremento" role="group" aria-label="Incrementos rápidos">
        <button
          type="button"
          class="btn-atajo"
          :disabled="formularioBloqueado"
          @click="aplicarMinimo"
        >
          Mínimo
        </button>
        <button
          type="button"
          class="btn-atajo"
          :disabled="formularioBloqueado"
          @click="sumarIncremento(5000)"
        >
          + $5.000
        </button>
        <button
          type="button"
          class="btn-atajo"
          :disabled="formularioBloqueado"
          @click="sumarIncremento(10000)"
        >
          + $10.000
        </button>
      </div>

      <button
        type="submit"
        class="btn-ofertar"
        :class="{ 'btn-finalizada': estaFinalizada }"
        :disabled="formularioBloqueado || Boolean(errorValidacion)"
      >
        <template v-if="estaFinalizada">{{ subasta.status === 'FINALIZADA' ? 'Subasta finalizada' : 'Plazo terminado' }}</template>
        <template v-else-if="enviando">Enviando oferta…</template>
        <template v-else>Ofertar</template>
      </button>
    </form>
  </div>
</template>

<style scoped>
.caja-puja {
  display: flex;
  flex-direction: column;
  gap: 0.85rem;
}

.form-puja {
  display: flex;
  flex-direction: column;
  gap: 0.65rem;
}

.etiqueta-campo {
  font-size: 0.88rem;
  font-weight: 700;
  color: var(--texto);
}

.fila-input {
  display: flex;
  align-items: center;
  border: 1px solid var(--borde);
  border-radius: 10px;
  background: var(--fondo);
  padding: 0 0.75rem;
}

.fila-input:focus-within {
  border-color: var(--primario);
}

.caja-puja button:focus-visible,
.fila-input:focus-within {
  outline: 2px solid var(--primario);
  outline-offset: 3px;
}

.prefijo-cop {
  font-weight: 700;
  color: var(--suave);
  margin-right: 0.45rem;
}

.campo-oferta {
  width: 100%;
  border: 0;
  background: transparent;
  color: var(--texto);
  font: inherit;
  font-size: 1.05rem;
  font-weight: 600;
  padding: 0.65rem 0;
  outline: none;
}

.campo-oferta:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.ayuda-minimo {
  margin: 0;
  font-size: 0.84rem;
  color: var(--suave);
}

.mensaje-validacion {
  margin: 0;
  font-size: 0.85rem;
  font-weight: 600;
  color: var(--error-texto);
}

.atajos-incremento {
  display: flex;
  gap: 0.5rem;
  flex-wrap: wrap;
}

.btn-atajo {
  border: 1px solid var(--borde);
  border-radius: 9px;
  background: var(--menta);
  color: var(--menta-texto);
  font: inherit;
  font-size: 0.84rem;
  font-weight: 600;
  padding: 0.42rem 0.75rem;
  cursor: pointer;
}

.btn-atajo:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.btn-ofertar {
  margin-top: 0.25rem;
  width: 100%;
  border: 0;
  border-radius: 10px;
  background: var(--primario);
  color: var(--primario-texto);
  font: inherit;
  font-size: 0.98rem;
  font-weight: 700;
  padding: 0.75rem 1.1rem;
  cursor: pointer;
}

.btn-ofertar:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.btn-finalizada {
  background: var(--borde);
  color: var(--suave);
}

.alerta-estado {
  border-radius: 10px;
  padding: 0.7rem 0.9rem;
  font-size: 0.88rem;
  display: flex;
  flex-direction: column;
  gap: 0.2rem;
}

.alerta-error {
  background: var(--error-fondo);
  border: 1px solid var(--error-borde);
  color: var(--error-texto);
}

.alerta-cerrada {
  background: var(--fondo);
  border: 1px solid var(--borde);
  color: var(--suave);
}

.alerta-aviso {
  background: var(--menta);
  color: var(--menta-texto);
}

.alerta-aviso a {
  color: inherit;
  font-weight: 700;
  text-decoration: underline;
}

.alerta-exito {
  background: var(--menta);
  border: 1px solid var(--primario);
  color: var(--menta-texto);
}
</style>
