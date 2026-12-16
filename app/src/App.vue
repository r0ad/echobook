<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'

import { apiBaseUrl, probeServer, type ProbeResult } from './api/client'
import AppShell from './components/AppShell.vue'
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

const serverDialog = ref(false)
const serverInput = ref('')
const currentBase = ref('')
const probing = ref(false)
const probeResult = ref<ProbeResult | null>(null)
const connectionError = ref('')
const deleteDialog = ref(false)
const deletePassword = ref('')
const deleting = ref(false)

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

function openDeleteDialog() {
  deletePassword.value = ''
  deleteDialog.value = true
}

async function confirmDeleteAccount() {
  if (deleting.value) return
  if (!deletePassword.value) {
    ElMessage.warning('请输入当前密码')
    return
  }
  deleting.value = true
  try {
    await auth.deleteAccount(deletePassword.value)
    deleteDialog.value = false
    deletePassword.value = ''
    await router.replace({ name: 'login' })
    ElMessage.success('账号已进入注销冷静期，30 天内可恢复')
  } catch (err) {
    ElMessage.error((err as Error).message || '注销失败')
  } finally {
    deleting.value = false
  }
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
  <router-view v-if="isLogin" />
  <AppShell
    v-else
    :book-id="bookId"
    :active-tab="activeTab"
    :user-name="auth.user?.displayName || auth.user?.email || ''"
    :connection-error="connectionError"
    @server="openServerDialog"
    @logout="logout"
    @delete-account="openDeleteDialog"
  >
    <router-view />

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

    <el-dialog
      v-model="deleteDialog"
      title="注销账号"
      width="460px"
      append-to-body
      @closed="deletePassword = ''"
    >
      <el-alert
        type="error"
        :closable="false"
        show-icon
        title="注销后书数据会被永久清理"
        description="注销后账号会立即退出，30 天内可用原邮箱和密码撤销注销。冷静期结束后，账号，以及你拥有或参与创建的书、讲述、记忆、成稿、照片和确认记录会被永久删除，无法恢复。"
      />
      <p class="server-hint">请输入当前密码确认这是你本人的操作。</p>
      <el-input
        v-model="deletePassword"
        data-testid="delete-account-password"
        type="password"
        show-password
        autocomplete="current-password"
        placeholder="当前密码"
        @keyup.enter="confirmDeleteAccount"
      />
      <template #footer>
        <el-button :disabled="deleting" @click="deleteDialog = false">取消</el-button>
        <el-button
          data-testid="confirm-delete-account"
          type="danger"
          :loading="deleting"
          @click="confirmDeleteAccount"
        >
          确认注销
        </el-button>
      </template>
    </el-dialog>
  </AppShell>
</template>
