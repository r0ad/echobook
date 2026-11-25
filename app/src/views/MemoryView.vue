<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { Memory, Story } from '../api/types'

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const stories = ref<Story[]>([])
const memories = ref<Memory[]>([])
const status = ref<'pending' | 'confirmed' | 'dismissed'>('pending')
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    memories.value = await api.listMemories(bookId.value, status.value)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

async function extract(story: Story) {
  error.value = ''
  try {
    await api.extractMemories(story.id)
    status.value = 'pending'
    await load()
    ElMessage.success('已抽出候选记忆')
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function confirm(memory: Memory) {
  try {
    await api.confirmMemory(memory.id)
    await load()
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function dismiss(memory: Memory) {
  try {
    await api.dismissMemory(memory.id)
    await load()
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function switchStatus(next: 'pending' | 'confirmed' | 'dismissed') {
  status.value = next
  await load()
}

onMounted(async () => {
  try {
    stories.value = await api.listStories(bookId.value)
  } catch (e) {
    error.value = (e as Error).message
  }
  await load()
})
</script>

<template>
  <section>
    <h1>记性</h1>
    <p class="muted">AI 记得的每一条，都能点回原话。待确认的不算事实。</p>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />

    <div class="card">
      <div class="row">
        <strong>从讲述里抽</strong>
        <span class="muted">选一段：</span>
        <el-button
          v-for="story in stories.slice(0, 3)"
          :key="story.id"
          size="small"
          data-testid="extract-memory"
          @click="extract(story)"
        >
          第 {{ stories.indexOf(story) + 1 }} 段
        </el-button>
        <span v-if="stories.length === 0" class="muted">还没有讲述，先去写一段。</span>
      </div>
    </div>

    <el-tabs :model-value="status" @tab-change="switchStatus">
      <el-tab-pane label="待确认" name="pending" />
      <el-tab-pane label="已确认" name="confirmed" />
      <el-tab-pane label="已忽略" name="dismissed" />
    </el-tabs>

    <div v-if="loading" class="muted">正在翻记忆…</div>
    <el-empty v-else-if="memories.length === 0" description="这里暂时是空的。抽一段讲述试试。" />

    <article v-for="memory in memories" :key="memory.id" class="card" data-testid="memory-item">
      <div class="row">
        <el-tag size="small">{{ memory.type }}</el-tag>
        <strong>{{ memory.value }}</strong>
        <span class="spacer"></span>
        <el-button
          v-if="memory.status === 'pending'"
          type="primary"
          size="small"
          data-testid="confirm-memory"
          @click="confirm(memory)"
        >
          确认
        </el-button>
        <el-button
          v-if="memory.status === 'pending'"
          size="small"
          data-testid="dismiss-memory"
          @click="dismiss(memory)"
        >
          忽略
        </el-button>
      </div>
      <div class="quote">原话：{{ memory.quote }}</div>
    </article>
  </section>
</template>
