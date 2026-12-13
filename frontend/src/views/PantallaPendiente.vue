<script setup>
// Marcador de las pantallas que se construyen en tareas posteriores.
defineProps({
  titulo: { type: String, required: true },
  tarea: { type: String, default: '' },
})
</script>

<template>
  <section>
    <h1>{{ titulo }}</h1>
    <p class="subtitulo">Esta función aún no está disponible.</p>
  </section>
</template>
