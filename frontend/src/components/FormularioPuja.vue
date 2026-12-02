<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { sesion } from '../stores/sesion'
import {
  calcularMinimoPuja,
  esSubastaPropia,
  registrarPuja,
  releerLiderSubasta,
} from '../services/pujas'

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

const emit = defineEmits(['puja-registrada', 'lider-actualizado'])

const route = useRoute()

const montoInput = ref('')
const enviando = ref(false)
const errorValidacion = ref('')
const alertaServidor = ref(null)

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

function limpiarMensajes() {
  errorValidacion.value = ''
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
  const baseActual = parsearMontoEntrada(montoInput.value)
  const base = Number.isFinite(baseActual) && baseActual >= montoMinimo.value ? baseActual : montoMinimo.value
  establecerMonto(base + extra)
}

watch(
  () => props.subasta?.id,
  () => {
    limpiarMensajes()
    montoInput.value = String(montoMinimo.value)
  },
  { immediate: true }
)

function parsearMontoEntrada(crudo) {
  if (typeof crudo === 'number') return crudo
  const texto = String(crudo ?? '').trim()
  if (!texto) return NaN
  const soloDigitos = texto.replace(/[.\s]/g, '')
  if (!/^\d+$/.test(soloDigitos)) return NaN
  return Number(soloDigitos)
}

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
  return ''
}

async function manejarEnvio() {
  if (enviando.value) return
  limpiarMensajes()

  if (estaFinalizada.value) {
    alertaServidor.value = {
      tipo: 'cerrada',
      texto: 'Esta subasta ya terminó; no se aceptan más ofertas.',
    }
    return
  }

  if (!tieneSesion.value) {
    errorValidacion.value = 'Debes iniciar sesión para realizar una oferta.'
    return
  }

  if (esPropia.value) {
    alertaServidor.value = {
      tipo: 'propia',
      texto: 'No puedes ofertar en tu propia subasta.',
    }
    return
  }

  const valorNumero = parsearMontoEntrada(montoInput.value)
  const msgLocal = validarMontoLocal(valorNumero)
  if (msgLocal) {
    errorValidacion.value = msgLocal
    return
  }

  enviando.value = true
  try {
    const estadoActualizado = await registrarPuja(props.subasta.id, {
      amount: valorNumero,
      subasta: props.subasta,
    })

    alertaServidor.value = {
      tipo: 'exito',
      texto: `Oferta registrada por ${moneda.format(valorNumero)} COP.`,
    }
    emit('puja-registrada', estadoActualizado)

    const siguienteMin =
      estadoActualizado?.minimumBid || valorNumero + Number(props.subasta?.minIncrement || 1000)
    montoInput.value = String(siguienteMin)
  } catch (e) {
    if (e.status === 422) {
      alertaServidor.value = {
        tipo: '422',
        texto: e.data?.message || `Tu oferta debe ser de al menos ${moneda.format(montoMinimo.value)} COP.`,
      }
      if (e.data?.minimumBid) {
        montoInput.value = String(e.data.minimumBid)
      }
    } else if (e.status === 409) {
      const estadoLider = await releerLiderSubasta(props.subasta.id, props.subasta).catch(() => null)
      if (estadoLider) {
        emit('lider-actualizado', estadoLider)
      }

      if (e.data?.code === 'AUCTION_CLOSED' || estadoLider?.status === 'FINALIZADA') {
        alertaServidor.value = {
          tipo: 'cerrada',
          texto: 'Esta subasta ya terminó; no se aceptan más ofertas.',
        }
      } else {
        const nuevoMin = Number(estadoLider?.minimumBid || e.data?.minimumBid || 0)
        alertaServidor.value = {
          tipo: '409',
          texto:
            nuevoMin > 0
              ? `Alguien ofertó antes que tú. El mínimo ahora es ${moneda.format(nuevoMin)} COP.`
              : e.data?.message || 'Alguien ofertó antes que tú. El monto mínimo se actualizó.',
        }
        if (nuevoMin > 0) {
          montoInput.value = String(nuevoMin)
        }
      }
    } else if (e.status === 403 || e.data?.code === 'OWN_AUCTION') {
      alertaServidor.value = {
        tipo: 'propia',
        texto: 'No puedes ofertar en tu propia subasta.',
      }
    } else {
      alertaServidor.value = {
        tipo: 'red',
        texto: 'No pudimos enviar tu oferta. Revisa tu conexión e inténtalo de nuevo. Tu oferta no se registró.',
      }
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

    <div
      v-else-if="alertaServidor"
      class="alerta-estado"
      :class="alertaServidor.tipo === 'exito' ? 'alerta-exito' : 'alerta-error'"
      :role="alertaServidor.tipo === 'exito' ? 'status' : 'alert'"
    >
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
          :disabled="formularioBloqueado"
          :aria-invalid="Boolean(errorValidacion || alertaServidor?.tipo === '422' || alertaServidor?.tipo === '409')"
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