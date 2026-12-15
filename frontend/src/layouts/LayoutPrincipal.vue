<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { sesion, salir } from '../stores/sesion'

const router = useRouter()
const temaOscuro = ref(false)
const menuAbierto = ref(false)
const errorSalida = ref('')

onMounted(() => {
  const guardado = localStorage.getItem('subastaweb_tema')
  if (guardado === 'oscuro') {
    temaOscuro.value = true
    document.documentElement.setAttribute('data-tema', 'oscuro')
  }
})

function alternarTema() {
  temaOscuro.value = !temaOscuro.value
  const nuevo = temaOscuro.value ? 'oscuro' : 'claro'
  document.documentElement.setAttribute('data-tema', nuevo)
  localStorage.setItem('subastaweb_tema', nuevo)
}

const enlacesUsuario = [
  { to: '/', texto: 'Catálogo', icono: 'catalogo' },
  { to: '/publicar', texto: 'Nueva subasta', icono: 'nueva' },
  { to: '/mis-subastas', texto: 'Mis subastas', icono: 'subastas' },
  { to: '/mis-ofertas', texto: 'Mis ofertas', icono: 'ofertas' },
]

const enlacesAdmin = [
  { to: '/', texto: 'Catálogo', icono: 'catalogo' },
  { to: '/admin', texto: 'Bandeja de revisión', icono: 'bandeja' },
  { to: '/admin/usuarios', texto: 'Usuarios', icono: 'usuarios' },
]

const enlaces = computed(() => {
  if (!sesion.usuario) return [enlacesUsuario[0]]
  if (sesion.usuario.role === 'ADMIN') return enlacesAdmin
  return enlacesUsuario
})

async function cerrar() {
  menuAbierto.value = false
  errorSalida.value = ''
  try {
    await salir()
  } catch {
    errorSalida.value = 'No se pudo confirmar el cierre de sesión. Comprueba la conexión e inténtalo de nuevo.'
    return
  }
  router.push({ name: 'login' })
}
</script>

<template>
  <div class="layout-app">
    <!-- Barra superior solo visible en pantallas móviles (< 768px) -->
    <header class="barra-movil">
      <router-link to="/" class="marca">
        <span class="logo-cuadro" aria-hidden="true">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none">
            <path d="M14.5 5.5L18.5 9.5L11.5 16.5L7.5 12.5L14.5 5.5Z" fill="#FFFFFF" />
            <path d="M13 11L17.5 15.5" stroke="#FFFFFF" stroke-width="2.4" stroke-linecap="round" />
            <rect x="5" y="18.5" width="10" height="2.5" rx="1.25" fill="#FFC53D" />
          </svg>
        </span>
        <span>SubastaWeb</span>
      </router-link>
      <button type="button" class="btn-hamburguesa" aria-label="Abrir menú" @click="menuAbierto = !menuAbierto">
        ☰
      </button>
    </header>

    <!-- Menú lateral izquierdo (Sidebar igual a los mockups) -->
    <aside class="sidebar" :class="{ abierto: menuAbierto }">
      <div class="sidebar-top">
        <router-link to="/" class="marca" @click="menuAbierto = false">
          <span class="logo-cuadro" aria-hidden="true">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none">
              <path d="M14.5 5.5L18.5 9.5L11.5 16.5L7.5 12.5L14.5 5.5Z" fill="#FFFFFF" />
              <path d="M13 11L17.5 15.5" stroke="#FFFFFF" stroke-width="2.4" stroke-linecap="round" />
              <rect x="5" y="18.5" width="10" height="2.5" rx="1.25" fill="#FFC53D" />
            </svg>
          </span>
          <span class="marca-texto">SubastaWeb</span>
        </router-link>

        <span v-if="sesion.usuario?.role === 'ADMIN'" class="badge-admin">Administrador</span>

        <nav class="nav-lateral" aria-label="Principal">
          <router-link
            v-for="e in enlaces"
            :key="e.to"
            :to="e.to"
            class="item-nav"
            @click="menuAbierto = false"
          >
            <!-- Iconos SVG según el mockup -->
            <svg v-if="e.icono === 'catalogo'" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <rect x="3" y="3" width="7" height="7" rx="1.5" />
              <rect x="14" y="3" width="7" height="7" rx="1.5" />
              <rect x="3" y="14" width="7" height="7" rx="1.5" />
              <rect x="14" y="14" width="7" height="7" rx="1.5" />
            </svg>
            <svg v-else-if="e.icono === 'nueva'" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <circle cx="12" cy="12" r="9" />
              <path d="M12 8v8M8 12h8" stroke-linecap="round" />
            </svg>
            <svg v-else-if="e.icono === 'subastas' || e.icono === 'bandeja'" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <path d="M3 7h18v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7z" />
              <path d="M3 7l2-3h14l2 3M9 12h6" stroke-linecap="round" />
            </svg>
            <svg v-else-if="e.icono === 'usuarios'" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <circle cx="9" cy="8" r="3.5" />
              <path d="M3 19c0-3.3 2.7-6 6-6s6 2.7 6 6" stroke-linecap="round" />
              <circle cx="17.5" cy="9.5" r="2.5" />
              <path d="M16 19c0-2.1 1.4-3.9 3.5-4.4" stroke-linecap="round" />
            </svg>
            <svg v-else width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <circle cx="12" cy="12" r="9" />
              <path d="M12 7v5l3 2" stroke-linecap="round" />
            </svg>
            <span>{{ e.texto }}</span>
          </router-link>
        </nav>
      </div>

      <div class="sidebar-bottom">
        <button type="button" class="btn-tema" @click="alternarTema">
          {{ temaOscuro ? '☀️ Modo claro' : '🌙 Modo oscuro' }}
        </button>

        <template v-if="sesion.usuario">
          <div class="usuario-info">{{ sesion.usuario.fullName }}</div>
          <button type="button" class="btn-salir" @click="cerrar">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
            <span>Cerrar sesión</span>
          </button>
        </template>
        <template v-else>
          <router-link to="/login" class="btn-entrar-sidebar" @click="menuAbierto = false">Iniciar sesión</router-link>
        </template>
      </div>
    </aside>

    <main class="contenido-principal">
      <div class="contenedor-interior">
        <p v-if="errorSalida" role="alert">{{ errorSalida }}</p>
        <slot />
      </div>
    </main>
  </div>
</template>

<style scoped>
.layout-app {
  display: flex;
  min-height: 100vh;
  background: var(--fondo);
}

.barra-movil {
  display: none;
}

.sidebar {
  width: 245px;
  flex-shrink: 0;
  background: var(--superficie);
  border-right: 1px solid var(--borde);
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  padding: 1.5rem 1rem;
  position: sticky;
  top: 0;
  height: 100vh;
}

.marca {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  text-decoration: none;
  padding: 0 0.5rem;
}

.logo-cuadro {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: #047857;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.marca-texto {
  font-weight: 700;
  font-size: 1.15rem;
  color: var(--texto);
}

.badge-admin {
  display: inline-block;
  margin: 0.75rem 0.5rem 0;
  padding: 0.2rem 0.65rem;
  border-radius: 999px;
  background: var(--menta);
  color: var(--menta-texto);
  font-size: 0.78rem;
  font-weight: 600;
}

.nav-lateral {
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
  margin-top: 1.5rem;
}

.item-nav {
  position: relative;
  display: flex;
  align-items: center;
  gap: 0.75rem;
  min-height: 44px;
  padding: 0.6rem 0.85rem;
  border-radius: 10px;
  color: var(--texto);
  text-decoration: none;
  font-size: 0.95rem;
  font-weight: 500;
}

.item-nav:hover {
  background: var(--fondo);
}

.item-nav.router-link-exact-active {
  background: var(--menta);
  color: var(--menta-texto);
  font-weight: 600;
}

.item-nav.router-link-exact-active::before {
  content: '';
  position: absolute;
  left: -1rem;
  top: 8px;
  bottom: 8px;
  width: 4px;
  border-radius: 0 4px 4px 0;
  background: var(--primario);
}

.sidebar-bottom {
  display: flex;
  flex-direction: column;
  gap: 0.5rem;
  padding-top: 1rem;
  border-top: 1px solid var(--borde);
}

.usuario-info {
  font-size: 0.85rem;
  color: var(--suave);
  padding: 0 0.75rem;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.btn-tema,
.btn-salir {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  width: 100%;
  padding: 0.55rem 0.75rem;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: var(--texto);
  font: inherit;
  font-size: 0.92rem;
  cursor: pointer;
  text-align: left;
}

.btn-tema:hover,
.btn-salir:hover {
  background: var(--fondo);
}

.btn-entrar-sidebar {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 44px;
  border-radius: 10px;
  background: var(--primario);
  color: var(--primario-texto);
  text-decoration: none;
  font-weight: 600;
}

.contenido-principal {
  flex: 1;
  padding: 2rem;
  min-width: 0;
}

.contenedor-interior {
  max-width: 1020px;
  margin: 0 auto;
}

/* Adaptación móvil desde 360px según guía de accesibilidad */
@media (max-width: 768px) {
  .layout-app {
    flex-direction: column;
  }

  .barra-movil {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 0.75rem 1rem;
    background: var(--superficie);
    border-bottom: 1px solid var(--borde);
  }

  .btn-hamburguesa {
    border: 1px solid var(--borde);
    background: var(--superficie);
    color: var(--texto);
    border-radius: 8px;
    padding: 0 0.75rem;
    font-size: 1.25rem;
    cursor: pointer;
  }

  .sidebar {
    display: none;
    position: static;
    width: 100%;
    height: auto;
    border-right: 0;
    border-bottom: 1px solid var(--borde);
  }

  .sidebar.abierto {
    display: flex;
  }

  .contenido-principal {
    padding: 1.25rem 1rem;
  }
}
</style>