<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'

import { apiBaseUrl, probeServer, type ProbeResult } from './api/client'
import { API_BASE_STORAGE_KEY, resolveApiBase } from './lib/endpoint'
import { UNAUTHORIZED_EVENT } from './lib/session'
import { useAuthStore } from './stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const isLogin = computed(() => route.name === 'login')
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

const serverDialog = ref(false)
const serverInput = ref('')
const currentBase = ref('')
const probing = ref(false)
const probeResult = ref<ProbeResult | null>(null)
const connectionError = ref('')

async function checkConnection() {
  const base = apiBaseUrl() || window.location.origin
  const result = await probeServer(base)
  connectionError.value = result.ok ? '' : result.message
}

onMounted(() => {
  checkConnection()
  if (auth.isAuthenticated) {
    auth.loadMe().catch(() => {
      // 401 由 UNAUTHORIZED_EVENT 统一跳转。
    })
  }
  window.addEventListener(UNAUTHORIZED_EVENT, handleUnauthorized)
})

onBeforeUnmount(() => {
  window.removeEventListener(UNAUTHORIZED_EVENT, handleUnauthorized)
})

function handleUnauthorized() {
  auth.clear()
  if (route.name !== 'login') {
    router.replace({ name: 'login', query: { next: route.fullPath } })
  }
}

async function logout() {
  await auth.logout()
  await router.replace({ name: 'login' })
  ElMessage.success('已退出登录')
}

function openServerDialog() {
  serverInput.value = localStorage.getItem(API_BASE_STORAGE_KEY) || ''
  currentBase.value = apiBaseUrl() || '同源（开发代理）'
  probeResult.value = null
  serverDialog.value = true
}

function saveServerBase() {
  const raw = serverInput.value.trim()
  if (!raw) {
    clearServerBase()
    return
  }
  const normalized = resolveApiBase(raw)
  if (!normalized) {
    ElMessage.warning('地址需要以 http:// 或 https:// 开头，例如 http://127.0.0.1:18080')
    return
  }
  localStorage.setItem(API_BASE_STORAGE_KEY, normalized)
  currentBase.value = normalized
  serverDialog.value = false
  ElMessage.success(`后端地址已保存：${normalized}`)
  void checkConnection()
}

async function testServer() {
  probing.value = true
  probeResult.value = null
  try {
    probeResult.value = await probeServer(serverInput.value || apiBaseUrl())
  } finally {
    probing.value = false
  }
}

function clearServerBase() {
  localStorage.removeItem(API_BASE_STORAGE_KEY)
  serverInput.value = ''
  currentBase.value = apiBaseUrl() || '同源（开发代理）'
  ElMessage.success('已清除，恢复开发代理/同源')
  void checkConnection()
}
</script>

<template>
  <div v-if="isLogin" class="auth-shell">
    <router-view />
  </div>
  <div v-else class="shell">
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
      <el-button class="server-btn" text size="small" @click="openServerDialog">服务器</el-button>
      <span v-if="auth.user" class="user-chip">{{ auth.user.displayName || auth.user.email }}</span>
      <el-button v-if="auth.user" link size="small" @click="logout">退出</el-button>
    </header>
    <div v-if="connectionError" class="connection-bar">
      <el-alert :title="`连不上后端：${connectionError}`" type="warning" :closable="false" show-icon />
      <el-button class="connection-action" link type="primary" @click="openServerDialog">设置服务器</el-button>
    </div>
    <router-view />
    <van-tabbar class="mobile-tabbar" :model-value="activeTab" route safe-area-inset-bottom>
      <van-tabbar-item replace to="/">书架</van-tabbar-item>
      <van-tabbar-item replace :to="bookPath('')">讲述</van-tabbar-item>
      <van-tabbar-item replace :to="bookPath('/conversation')">会话</van-tabbar-item>
      <van-tabbar-item replace :to="bookPath('/memory')">记忆</van-tabbar-item>
      <van-tabbar-item replace :to="bookPath('/outline')">目录</van-tabbar-item>
    </van-tabbar>

    <el-dialog v-model="serverDialog" title="后端地址" width="440px" append-to-body>
      <p class="server-hint">留空表示同源（开发时由 Vite 代理转发）。桌面应用请填写可访问的后端，例如 http://127.0.0.1:18080。</p>
      <el-input v-model="serverInput" placeholder="http://127.0.0.1:18080" clearable @input="probeResult = null" />
      <div class="server-test">
        <el-button :loading="probing" size="small" @click="testServer">测试连接</el-button>
        <span v-if="probeResult" :class="['server-result', probeResult.ok ? 'ok' : 'fail']">{{ probeResult.message }}</span>
      </div>
      <p class="server-current">当前生效：{{ currentBase }}</p>
      <template #footer>
        <el-button @click="clearServerBase">清除</el-button>
        <el-button type="primary" @click="saveServerBase">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>