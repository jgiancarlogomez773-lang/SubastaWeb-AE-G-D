<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { sesion } from '../stores/sesion'
import { calcularMinimoPuja, esSubastaPropia, registrarPuja } from '../services/pujas'

const props = defineProps({
  subasta: {
    type: Object,
    required: true,
  },
  tiempoVencido: {
    type: Boolean,
    default: false,
  },
})

const emit = defineEmits(['puja-registrada', 'conflicto-actualizado'])

const route = useRoute()

const montoInput = ref('')
const enviando = ref(false)
const errorValidacion = ref('')
const errorServidor = ref('')
const tipoErrorServidor = ref('') // '422' | '409' | 'propia' | 'cerrada' | 'red' | ''
const mensajeExito = ref('')

const moneda = new Intl.NumberFormat('es-CO', {
  style: 'currency',
  currency: 'COP',
  maximumFractionDigits: 0,
})

const estaFinalizada = computed(
  () => props.subasta?.status === 'FINALIZADA' || Boolean(props.tiempoVencido)
)

const esPropia = computed(() => esSubastaPropia(props.subasta, sesion.usuario))

const tieneSesion = computed(() => Boolean(sesion.usuario))

const tieneOfertas = computed(() => Number(props.subasta?.bidsCount || 0) > 0)

const montoMinimo = computed(() => calcularMinimoPuja(props.subasta))

const referenciaMinimoTexto = computed(() => {
  if (!tieneOfertas.value && Number(props.subasta?.currentPrice || 0) <= Number(props.subasta?.startingPrice || 0)) {
    return 'precio inicial'
  }
  const inc = Number(props.subasta?.minIncrement || 1000)
  return `oferta líder + ${moneda.format(inc)} COP`
})

const formularioBloqueado = computed(
  () => enviando.value || estaFinalizada.value || esPropia.value || !tieneSesion.value
)

function establecerMonto(valor) {
  errorValidacion.value = ''
  errorServidor.value = ''
  tipoErrorServidor.value = ''
  mensajeExito.value = ''
  montoInput.value = String(Math.max(0, Math.round(Number(valor) || 0)))
}

function aplicarMinimo() {
  establecerMonto(montoMinimo.value)
}

function sumarIncremento(extra) {
  const baseActual = Number(montoInput.value)
  const base = Number.isFinite(baseActual) && baseActual >= montoMinimo.value ? baseActual : montoMinimo.value
  establecerMonto(base + extra)
}

watch(
  () => [props.subasta?.id, montoMinimo.value],
  () => {
    if (!montoInput.value || Number(montoInput.value) < montoMinimo.value) {
      montoInput.value = String(montoMinimo.value)
    }
  },
  { immediate: true }
)

function validarMontoLocal(valorNumero) {
  if (montoInput.value === '' || !Number.isFinite(valorNumero) || valorNumero <= 0) {
    return 'Ingresa un monto válido en pesos colombianos (COP).'
  }
  if (!Number.isInteger(valorNumero)) {
    return 'El monto debe ser un número entero en COP.'
  }
  if (valorNumero < montoMinimo.value) {
    return `Tu oferta debe ser de al menos ${moneda.format(montoMinimo.value)} COP.`
  }
  return ''
}

async function manejarEnvio() {
  errorValidacion.value = ''
  errorServidor.value = ''
  tipoErrorServidor.value = ''
  mensajeExito.value = ''

  if (estaFinalizada.value) {
    tipoErrorServidor.value = 'cerrada'
    errorServidor.value = 'Esta subasta ya terminó; no se aceptan más ofertas.'
    return
  }

  if (!tieneSesion.value) {
    errorValidacion.value = 'Debes iniciar sesión para realizar una oferta.'
    return
  }

  if (esPropia.value) {
    tipoErrorServidor.value = 'propia'
    errorServidor.value = 'No puedes ofertar en tu propia subasta.'
    return
  }

  const valorNumero = Number(String(montoInput.value).replace(/[^\d]/g, ''))
  const msgLocal = validarMontoLocal(valorNumero)
  if (msgLocal) {
    errorValidacion.value = msgLocal
    return
  }

  enviando.value = true
  try {
    // La validación local no sustituye la validación del backend
    const resultado = await registrarPuja(props.subasta.id, {
      amount: valorNumero,
      subasta: props.subasta,
    })
    mensajeExito.value = `Oferta registrada por ${moneda.format(valorNumero)} COP.`
    emit('puja-registrada', resultado)
    const nuevoMin = resultado?.minimumBid || valorNumero + Number(props.subasta?.minIncrement || 1000)
    montoInput.value = String(nuevoMin)
  } catch (e) {
    if (e.status === 422) {
      tipoErrorServidor.value = '422'
      errorServidor.value =
        e.data?.message || `Tu oferta debe ser de al menos ${moneda.format(montoMinimo.value)} COP.`
      if (e.data?.minimumBid) {
        montoInput.value = String(e.data.minimumBid)
      }
    } else if (e.status === 409) {
      if (e.data?.code === 'AUCTION_CLOSED') {
        tipoErrorServidor.value = 'cerrada'
        errorServidor.value = 'Esta subasta ya terminó; no se aceptan más ofertas.'
      } else {
        tipoErrorServidor.value = '409'
        const nuevoMin = Number(e.data?.minimumBid || 0)
        errorServidor.value =
          e.data?.message ||
          (nuevoMin > 0
            ? `Alguien ofertó antes que tú. El mínimo ahora es ${moneda.format(nuevoMin)} COP.`
            : 'Alguien ofertó antes que tú. El monto mínimo se actualizó.')
        if (nuevoMin > 0) {
          montoInput.value = String(nuevoMin)
        }
        emit('conflicto-actualizado', e.data)
      }
    } else if (e.status === 403 || e.data?.code === 'OWN_AUCTION') {
      tipoErrorServidor.value = 'propia'
      errorServidor.value = 'No puedes ofertar en tu propia subasta.'
    } else {
      tipoErrorServidor.value = 'red'
      errorServidor.value =
        'No pudimos enviar tu oferta. Revisa tu conexión e inténtalo de nuevo. Tu oferta no se registró.'
    }
  } finally {
    enviando.value = false
  }
}
</script>

<template>
  <div class="caja-puja" aria-live="polite">
    <div v-if="estaFinalizada" class="alerta-estado alerta-cerrada" role="status">
      <strong>Subasta finalizada</strong>
      <span>Esta subasta ya terminó; no se aceptan más ofertas.</span>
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

    <div v-else-if="esPropia" class="alerta-estado alerta-error" role="alert">
      <strong>No puedes ofertar en tu propia subasta.</strong>
    </div>

    <div v-if="errorServidor && !esPropia && !estaFinalizada" class="alerta-estado alerta-error" role="alert">
      <strong>{{ errorServidor }}</strong>
    </div>

    <div v-if="mensajeExito" class="alerta-estado alerta-exito" role="status">
      <strong>{{ mensajeExito }}</strong>
    </div>

    <form class="form-puja" @submit.prevent="manejarEnvio" novalidate>
      <label class="etiqueta-campo" for="input-oferta-cop">Tu oferta (COP)</label>

      <div class="fila-input">
        <span class="prefijo-cop" aria-hidden="true">$</span>
        <input
          id="input-oferta-cop"
          v-model="montoInput"
          type="number"
          inputmode="numeric"
          min="1"
          step="1000"
          :disabled="formularioBloqueado"
          :aria-invalid="Boolean(errorValidacion || tipoErrorServidor === '422' || tipoErrorServidor === '409')"
          class="campo-oferta"
          @input="errorValidacion = ''"
        />
      </div>

      <p class="ayuda-minimo">
        Mínimo <strong>{{ moneda.format(montoMinimo) }} COP</strong> ({{ referenciaMinimoTexto }}).
      </p>

      <p v-if="errorValidacion" class="mensaje-validacion" role="alert">
        {{ errorValidacion }}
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
        :disabled="formularioBloqueado"
      >
        <template v-if="estaFinalizada">Subasta finalizada</template>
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