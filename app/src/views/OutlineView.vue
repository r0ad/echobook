<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api/client'
import type { Outline } from '../api/types'
import { themeLabel } from '../lib/themes'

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
    <h1>目录</h1>
    <p class="muted">12 个主题，先归类，再成书。空着的主题会列入缺口。</p>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />

    <div class="card">
      <div class="row">
        <el-button type="primary" data-testid="generate-outline" :loading="generating" @click="generate">
          生成目录
        </el-button>
        <span v-if="outline" class="muted">
          v{{ outline.version }} · {{ outline.totalStories }} 段 · {{ outline.chapters.length }} 章
        </span>
        <span class="spacer"></span>
        <router-link v-if="outline" :to="`/books/${bookId}/preview`">
          <el-button size="small">做成书看看</el-button>
        </router-link>
      </div>
    </div>

    <div v-if="loading" class="muted">正在翻目录…</div>
    <el-empty v-else-if="!outline" description="还没有目录。点「生成目录」，把散落的讲述归成章。" />

    <template v-else>
      <article v-for="chapter in outline.chapters" :key="chapter.theme" class="card" data-testid="chapter-item">
        <div class="row">
          <strong>{{ themeLabel(chapter.theme) }}</strong>
          <span class="muted">{{ chapter.title }} · {{ chapter.count }} 篇</span>
        </div>
      </article>

      <div class="card">
        <strong>缺口 <span data-testid="gap-count">{{ outline.gaps.length }}</span> 个</strong>
        <p class="muted">
          <el-tag v-for="gap in outline.gaps" :key="gap" size="small" style="margin: 4px 6px 0 0">
            {{ themeLabel(gap) }}
          </el-tag>
          <span v-if="outline.gaps.length === 0">主题都齐了。</span>
        </p>
      </div>
    </template>
  </section>
</template>
