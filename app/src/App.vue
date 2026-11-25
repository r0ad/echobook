<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()
const bookId = computed(() => (route.params.bookId as string) || '')
</script>

<template>
  <div class="shell">
    <header class="topbar">
      <div class="brand">
        回声册 <small>EchoBook</small>
      </div>
      <nav class="nav">
        <router-link to="/">书架</router-link>
        <template v-if="bookId">
          <router-link :to="`/books/${bookId}`">讲述</router-link>
          <router-link :to="`/books/${bookId}/conversation`">会话</router-link>
          <router-link :to="`/books/${bookId}/memory`">记忆</router-link>
          <router-link :to="`/books/${bookId}/draft`">成稿</router-link>
          <router-link :to="`/books/${bookId}/outline`">目录</router-link>
          <router-link :to="`/books/${bookId}/preview`">预览</router-link>
        </template>
      </nav>
    </header>
    <router-view />
  </div>
</template>
