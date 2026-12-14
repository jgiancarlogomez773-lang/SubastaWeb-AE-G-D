<template>
  <section>
    <h1>Acceso denegado</h1>
    <p class="subtitulo">No tienes permiso para ver esta página.</p>
    <p v-if="$route.query.seccion === 'admin'">Esta sección es solo para administradores.</p>
    <router-link to="/">Volver al catálogo</router-link>
  </section>
</template>
