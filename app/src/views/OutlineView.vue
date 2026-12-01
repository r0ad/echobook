<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api/client'
import type { Outline } from '../api/types'
import { themeLabel } from '../lib/themes'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const outline = ref<Outline | null>(null)
const generating = ref(false)
const error = ref('')
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    outline.value = await api.getOutline(bookId.value)
  } catch {
    outline.value = null
  } finally {
    loading.value = false
  }
}

async function generate() {
  generating.value = true
  error.value = ''
  try {
    outline.value = await api.generateOutline(bookId.value)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    generating.value = false
  }
}

onMounted(load)
</script>

<template>
  <section>
    <PageHeader
      eyebrow="目录"
      title="十二个主题，把这辈子慢慢归位。"
      description="先把讲述分进章，再补空着的主题。缺口不是缺点，是下一次想问的话。"
    >
      <template #actions>
        <el-button type="primary" data-testid="generate-outline" :loading="generating" @click="generate">生成目录</el-button>
        <el-button v-if="outline" @click="$router.push(`/books/${bookId}/preview`)">做成书看看</el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />

    <div v-if="outline" class="row" style="margin-bottom: 16px">
      <span class="muted">v{{ outline.version }} · {{ outline.totalStories }} 段 · {{ outline.chapters.length }} 章</span>
      <span class="spacer"></span>
      <span class="muted">共 {{ outline.gaps.length }} 个缺口主题</span>
    </div>

    <div v-if="loading" class="muted">正在翻目录…</div>
    <EmptyState
      v-else-if="!outline"
      title="还没有目录。"
      hint="点「生成目录」，把散落的讲述归成章。之后可以再生成新版本。"
    />

    <template v-else>
      <div class="chapter-grid">
        <article v-for="(chapter, index) in outline.chapters" :key="chapter.theme" class="chapter-card" data-testid="chapter-item">
          <span class="chapter-no">{{ index + 1 }}</span>
          <h3>{{ themeLabel(chapter.theme) }}</h3>
          <p class="chapter-meta">{{ chapter.title }} · {{ chapter.count }} 篇</p>
        </article>
      </div>

      <div class="gap-block">
        <div class="row">
          <h2 style="font-size: 17px">缺口 <span data-testid="gap-count">{{ outline.gaps.length }}</span> 个</h2>
        </div>
        <div class="gap-list">
          <span v-for="gap in outline.gaps" :key="gap" class="gap-tag">{{ themeLabel(gap) }}</span>
          <span v-if="outline.gaps.length === 0" class="muted">主题都齐了。</span>
        </div>
      </div>
    </template>
  </section>
</template>
