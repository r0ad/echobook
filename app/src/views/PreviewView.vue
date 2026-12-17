<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api/client'
import { finalSourceSummary, type FinalSourceSummary } from '../lib/finalSelection'
import { previewUnoutlinedNotice } from '../lib/previewNotice'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const pages = ref(0)
const unoutlinedStories = ref(0)
const blobUrl = ref('')
const loading = ref(false)
const error = ref('')
const summary = ref<FinalSourceSummary | null>(null)
const unoutlinedNotice = computed(() => previewUnoutlinedNotice(unoutlinedStories.value))
let disposed = false

function releasePdf() {
  if (blobUrl.value) {
    URL.revokeObjectURL(blobUrl.value)
    blobUrl.value = ''
  }
  pages.value = 0
  unoutlinedStories.value = 0
}

async function refreshFinals() {
  const finals = await api.listFinals(bookId.value)
  if (disposed) return
  summary.value = finalSourceSummary(finals)
}

async function render() {
  if (loading.value || disposed) return
  loading.value = true
  error.value = ''
  // 旧 PDF 对应旧的最终稿选择；重新生成一开始就作废，失败时绝不把旧预览留在页面上。
  releasePdf()
  try {
    const result = await api.renderPreview(bookId.value)
    if (disposed) return
    blobUrl.value = URL.createObjectURL(result.blob)
    pages.value = result.pages
    unoutlinedStories.value = result.unoutlinedStories
    try {
      await refreshFinals()
    } catch (e) {
      if (!disposed) error.value = (e as Error).message
    }
  } catch (e) {
    if (disposed) return
    releasePdf()
    error.value = (e as Error).message || '生成预览失败，请稍后重试'
    // 409 往往意味着确认状态已经变了：顺手刷新来源统计，但保留原始错误文案。
    try {
      await refreshFinals()
    } catch {
      // 统计刷新失败不覆盖生成失败的提示。
    }
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    await refreshFinals()
  } catch (e) {
    if (!disposed) error.value = (e as Error).message
  }
})

onBeforeUnmount(() => {
  disposed = true
  releasePdf()
})
</script>

<template>
  <section>
    <PageHeader
      eyebrow="校对预览"
      title="先看看，它作为一本书的样子。"
      description="按当前最终稿选择生成校对预览，修改后需重新生成。封面、目录、章节按印刷版式排；现在还没有照片和页眉。"
    >
      <template #actions>
        <el-button type="primary" data-testid="render-preview" :loading="loading" @click="render">生成预览</el-button>
        <a v-if="blobUrl" :href="blobUrl" download="preview.pdf" data-testid="download-pdf">
          <el-button>下载 PDF</el-button>
        </a>
      </template>
    </PageHeader>

    <div v-if="summary" class="card preview-final-summary" data-testid="final-source-summary">
      <div class="section-label" style="margin-top: 0">最终稿来源</div>
      <div class="preview-final-counts">
        <span data-testid="final-count-draft">已确认成稿 {{ summary.confirmedDrafts }} 篇</span>
        <span data-testid="final-count-original">使用讲述原话 {{ summary.confirmedOriginals }} 篇</span>
        <span data-testid="final-count-unconfirmed">尚未确认，暂按原话 {{ summary.pendingOriginal }} 篇</span>
        <span
          v-if="summary.unavailableDrafts > 0"
          class="preview-unavailable-count"
          data-testid="final-count-unavailable"
        >
          确认成稿不可用 {{ summary.unavailableDrafts }} 篇
        </span>
      </div>
      <el-alert
        v-if="summary.unavailableDrafts > 0"
        type="warning"
        :closable="false"
        show-icon
        title="有确认成稿不可用，重新生成会失败，请回成稿页重新确认"
        data-testid="final-unavailable-alert"
      />
    </div>

    <el-alert
      v-if="error"
      class="error"
      type="error"
      :title="error"
      show-icon
      data-testid="preview-error"
    />

    <div v-if="pages" class="row" style="margin-bottom: 14px">
      <span class="muted" data-testid="preview-pages">共 {{ pages }} 页</span>
      <span class="spacer"></span>
      <span class="muted">170 × 240mm · 按最终稿生成</span>
    </div>

    <el-alert
      v-if="unoutlinedNotice"
      type="warning"
      :closable="false"
      show-icon
      :title="unoutlinedNotice"
      data-testid="preview-unoutlined-alert"
    >
      <router-link :to="`/books/${bookId}/outline`" data-testid="preview-outline-link">
        <el-button size="small" type="warning" plain>去目录页整理</el-button>
      </router-link>
    </el-alert>

    <div v-if="blobUrl" class="preview-frame">
      <iframe :src="blobUrl" title="PDF 预览"></iframe>
    </div>
    <EmptyState
      v-else-if="!error && !loading"
      title="还没有预览。"
      hint="每次生成都会按当前最终稿选择重排；改了成稿或确认选择后，再点一次生成。"
    />
  </section>
</template>
