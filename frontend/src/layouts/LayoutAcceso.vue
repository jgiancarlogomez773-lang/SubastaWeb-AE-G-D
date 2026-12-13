<template>
  <div class="acceso">
    <main class="tarjeta">
      <router-link to="/" class="marca-bloque" aria-label="Ir al catálogo de SubastaWeb">
        <span class="logo-icono" aria-hidden="true">
          <svg width="26" height="26" viewBox="0 0 24 24" fill="none">
            <path d="M14.5 5.5L18.5 9.5L11.5 16.5L7.5 12.5L14.5 5.5Z" fill="#FFFFFF" />
            <path d="M13 11L17.5 15.5" stroke="#FFFFFF" stroke-width="2.4" stroke-linecap="round" />
            <rect x="5" y="18.5" width="10" height="2.5" rx="1.25" fill="#FFC53D" />
          </svg>
        </span>
      </router-link>
      <slot />
    </main>
  </div>
</template>

<style scoped>
.acceso {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 1.5rem 1rem;
  background: var(--fondo);
}

.tarjeta {
  width: 100%;
  max-width: 440px;
  background: var(--superficie);
  border: 1px solid var(--borde);
  border-radius: 16px;
  padding: 2rem 1.75rem;
  box-shadow: 0 4px 20px rgba(11, 42, 51, 0.05);
}

.marca-bloque {
  display: flex;
  justify-content: center;
  margin-bottom: 1rem;
  text-decoration: none;
}

.logo-icono {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: #047857;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

/* Ajustes internos para que LoginView y RegistroView coincidan con el mockup */
.tarjeta :deep(h1) {
  text-align: center;
  margin-bottom: 0.25rem;
}

.tarjeta :deep(.subtitulo) {
  text-align: center;
  margin-bottom: 1.5rem;
}

.tarjeta :deep(input) {
  background: var(--superficie);
  color: var(--texto);
  border: 1px solid var(--borde-campo);
  border-radius: 10px;
}

.tarjeta :deep(button[type='submit']) {
  background: var(--primario);
  color: var(--primario-texto);
  border-radius: 10px;
  font-weight: 600;
}
.tarjeta :deep(.aviso),
.tarjeta :deep(.exito) {
  background: var(--menta);
  color: var(--menta-texto);
  border: 1px solid var(--primario);
  border-radius: 10px;
}

.tarjeta :deep(.error) {
  background: var(--error-fondo);
  border: 1px solid var(--error-borde);
  color: var(--error-texto);
}

.tarjeta :deep(.pie) {
  text-align: center;
  margin-top: 1.25rem;
}
</style>