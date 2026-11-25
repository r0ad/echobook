<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()
const bookId = computed(() => (route.params.bookId as string) || '')

const activeTab = computed(() => {
  switch (route.name) {
    case 'books':
      return 0
    case 'book':
      return 1
    case 'conversation':
      return 2
    case 'memory':
      return 3
    default:
      return 4
  }
})

function bookPath(suffix: string) {
  return bookId.value ? `/books/${bookId.value}${suffix}` : '/'
}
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
    <van-tabbar class="mobile-tabbar" :model-value="activeTab" route safe-area-inset-bottom>
      <van-tabbar-item replace to="/">书架</van-tabbar-item>
      <van-tabbar-item replace :to="bookPath('')">讲述</van-tabbar-item>
      <van-tabbar-item replace :to="bookPath('/conversation')">会话</van-tabbar-item>
      <van-tabbar-item replace :to="bookPath('/memory')">记忆</van-tabbar-item>
      <van-tabbar-item replace :to="bookPath('/outline')">目录</van-tabbar-item>
    </van-tabbar>
  </div>
</template>
