<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'

const props = defineProps<{
  bookId?: string
  activeTab?: number
  userName?: string
  connectionError?: string
}>()

const emit = defineEmits<{ (e: 'logout'): void; (e: 'server'): void; (e: 'delete-account'): void }>()

const hasBook = computed(() => Boolean(props.bookId))
const router = useRouter()

function bookPath(suffix: string) {
  return props.bookId ? `/books/${props.bookId}${suffix}` : '/'
}

function goTab(index: number) {
  const paths = ['/', bookPath(''), bookPath('/conversation'), bookPath('/memory'), bookPath('/outline')]
  const target = paths[index] ?? '/'
  if (router.currentRoute.value.path !== target) void router.push(target)
}
</script>

<template>
  <div class="shell">
    <header class="topbar">
      <router-link to="/" class="brand" aria-label="回声册书架">
        <span class="brand-mark">回</span>
        <span class="brand-text">
          <strong>回声册</strong>
          <small>EchoBook</small>
        </span>
      </router-link>

      <nav class="nav" aria-label="主导航">
        <router-link to="/">书架</router-link>
        <template v-if="hasBook">
          <router-link :to="bookPath('')">讲述</router-link>
          <router-link :to="bookPath('/conversation')">会话</router-link>
          <router-link :to="bookPath('/memory')">记忆</router-link>
          <router-link :to="bookPath('/draft')">成稿</router-link>
          <router-link :to="bookPath('/outline')">目录</router-link>
          <router-link :to="bookPath('/preview')">预览</router-link>
        </template>
      </nav>

      <div class="topbar-actions">
        <button class="icon-btn server-btn" type="button" title="后端地址" @click="emit('server')">
          服务器
        </button>
        <router-link v-if="userName" class="icon-btn account-link" to="/account/activity">
          安全记录
        </router-link>
        <span v-if="userName" class="user-chip">{{ userName }}</span>
        <button
          v-if="userName"
          class="icon-btn"
          data-testid="open-delete-account"
          type="button"
          @click="emit('delete-account')"
        >
          注销账号
        </button>
        <button v-if="userName" class="icon-btn" type="button" @click="emit('logout')">退出</button>
      </div>
    </header>

    <div v-if="connectionError" class="connection-bar">
      <el-alert :title="`连不上后端：${connectionError}`" type="warning" :closable="false" show-icon />
      <button class="connection-action" type="button" @click="emit('server')">设置服务器</button>
    </div>

    <main class="shell-main">
      <slot />
    </main>

    <van-tabbar class="mobile-tabbar" :model-value="activeTab ?? 0" safe-area-inset-bottom @change="goTab">
      <van-tabbar-item>书架</van-tabbar-item>
      <van-tabbar-item>讲述</van-tabbar-item>
      <van-tabbar-item>会话</van-tabbar-item>
      <van-tabbar-item>记忆</van-tabbar-item>
      <van-tabbar-item>目录</van-tabbar-item>
    </van-tabbar>
  </div>
</template>
