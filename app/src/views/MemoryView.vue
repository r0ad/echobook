<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { Memory, MemoryConflictGroup, Story } from '../api/types'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const stories = ref<Story[]>([])
const memories = ref<Memory[]>([])
const conflicts = ref<MemoryConflictGroup[]>([])
const status = ref<'pending' | 'confirmed' | 'dismissed'>('pending')
const loading = ref(false)
const error = ref('')

const typeLabel: Record<string, string> = {
  person: '人物',
  place: '地点',
  event: '事件',
  question: '未解',
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    memories.value = await api.listMemories(bookId.value, status.value)
    conflicts.value = await api.listMemoryConflicts(bookId.value)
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

async function resolve(memory: Memory) {
  try {
    await api.resolveMemoryConflict(memory.id)
    ElMessage.success('已保留这条，冲突记忆已忽略')
    await load()
  } catch (e) {
    error.value = (e as Error).message
  }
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
    <PageHeader
      eyebrow="记性"
      title="它记得的，都得能点回原话。"
      description="从讲述里抽出的人物、地点和还没答完的问题。待确认的，不算事实。"
    >
      <template #actions>
        <el-button @click="$router.push(`/books/${bookId}/conversation`)">去追问</el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />

    <div class="card">
      <div class="card-head">
        <div>
          <h2>从讲述里抽</h2>
          <p class="card-hint">选最近的一段，让回声册读一遍。</p>
        </div>
      </div>
      <div class="row">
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

    <div v-if="conflicts.length > 0" class="card" data-testid="memory-conflicts" style="margin-top: 16px">
      <h2>发现 {{ conflicts.length }} 处记忆冲突</h2>
      <p class="card-hint">同一件事有不同说法。请选择你认可的一条，其余会自动忽略；原话都会保留可查。</p>
      <div v-for="(group, index) in conflicts" :key="`${group.type}-${group.normalizedValue}-${index}`" style="margin-top: 12px">
        <p class="muted">{{ typeLabel[group.type.toLowerCase()] || group.type }} · {{ group.normalizedValue }}</p>
        <article v-for="memory in group.memories" :key="memory.id" class="memory-card" style="margin-top: 8px">
          <div class="memory-value">{{ memory.value }}</div>
          <div class="quote"><span class="quote-label">原话</span> {{ memory.quote }}</div>
          <el-button type="primary" size="small" :data-testid="`resolve-conflict-${memory.id}`" @click="resolve(memory)">保留这条</el-button>
        </article>
      </div>
    </div>

    <div class="memory-toolbar" style="margin: 18px 0 4px">
      <el-tabs :model-value="status" @tab-change="switchStatus($event as 'pending' | 'confirmed' | 'dismissed')">
        <el-tab-pane label="待确认" name="pending" />
        <el-tab-pane label="已确认" name="confirmed" />
        <el-tab-pane label="已忽略" name="dismissed" />
      </el-tabs>
      <span class="spacer"></span>
      <span class="muted">{{ memories.length }} 条</span>
    </div>

    <div v-if="loading" class="muted">正在翻记忆…</div>
    <EmptyState v-else-if="memories.length === 0" title="这里暂时是空的。" hint="抽一段讲述试试，或者先去多写几句。" />

    <div v-else class="memory-list">
      <article v-for="memory in memories" :key="memory.id" class="memory-card" data-testid="memory-item">
        <div class="memory-top">
          <span class="memory-type">{{ typeLabel[memory.type] || memory.type }}</span>
          <el-tag v-if="memory.status === 'confirmed'" size="small" type="success" effect="plain">已确认</el-tag>
        </div>
        <div class="memory-value">{{ memory.value }}</div>
        <div class="quote">
          <span class="quote-label">原话</span>
          {{ memory.quote }}
        </div>
        <div v-if="memory.status === 'pending'" class="memory-actions">
          <el-button type="primary" size="small" data-testid="confirm-memory" @click="confirm(memory)">确认</el-button>
          <el-button size="small" data-testid="dismiss-memory" @click="dismiss(memory)">忽略</el-button>
        </div>
      </article>
    </div>
  </section>
</template>
