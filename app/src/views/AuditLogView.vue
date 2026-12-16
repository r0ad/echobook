<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api } from '../api/client'
import type { AuditLogEntry } from '../api/types'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'
import SectionCard from '../components/SectionCard.vue'
import { auditActionLabel, auditResultLabel, auditTone, formatAuditTime } from '../lib/audit'

const MAX_ENTRIES = 50

const logs = ref<AuditLogEntry[]>([])
const loading = ref(false)
const error = ref('')

async function load() {
  if (loading.value) return
  loading.value = true
  error.value = ''
  try {
    logs.value = await api.listAuditLogs(MAX_ENTRIES)
  } catch (e) {
    error.value = (e as Error).message || '请稍后再试'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <section>
    <PageHeader
      eyebrow="账号 · 安全记录"
      title="安全记录"
      description="回看这个账号的登录活动。这里只显示最近 50 条，记录会保留 180 天。"
    >
      <template #actions>
        <el-button data-testid="audit-refresh" :loading="loading" @click="load">刷新</el-button>
      </template>
    </PageHeader>

    <el-alert
      v-if="error"
      data-testid="audit-error"
      type="error"
      :title="`安全记录暂时打不开：${error}`"
      show-icon
      :closable="false"
    >
      <template #default>
        <el-button size="small" @click="load">重试</el-button>
      </template>
    </el-alert>

    <div v-if="loading && logs.length === 0" class="muted">正在加载安全记录…</div>

    <EmptyState
      v-else-if="logs.length === 0 && !error"
      title="还没有登录记录。"
      hint="下次登录成功后，这里会记下时间。"
    />

    <SectionCard
      v-if="logs.length > 0"
      title="最近的登录活动"
      hint="这里不会显示密码、令牌或完整邮箱。看了可疑记录，可以退出后重新登录并更换密码。"
    >
      <ol class="audit-list" data-testid="audit-list">
        <li
          v-for="entry in logs"
          :key="entry.id"
          class="audit-entry"
          data-testid="audit-entry"
          :data-action="entry.action"
        >
          <div class="audit-main">
            <span :class="['audit-dot', `is-${auditTone(entry.action)}`]" aria-hidden="true"></span>
            <div>
              <div class="audit-title">{{ auditActionLabel(entry.action) }}</div>
              <div class="audit-note">{{ auditResultLabel(entry) }}</div>
            </div>
          </div>
          <time class="audit-time" :datetime="entry.createdAt">{{ formatAuditTime(entry.createdAt) }}</time>
        </li>
      </ol>
    </SectionCard>
  </section>
</template>
