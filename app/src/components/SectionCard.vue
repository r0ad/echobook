<script setup lang="ts">
defineProps<{ title?: string; hint?: string; flat?: boolean }>()
</script>

<template>
  <section class="card" :class="{ 'card-flat': flat }">
    <header v-if="title || $slots.actions" class="card-head">
      <div>
        <h2 v-if="title">{{ title }}</h2>
        <p v-if="hint" class="card-hint">{{ hint }}</p>
      </div>
      <slot name="actions" />
    </header>
    <slot />
  </section>
</template>
