<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api/client'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const pages = ref(0)
const blobUrl = ref('')
const loading = ref(false)
const error = ref('')

async function render() {
  loading.value = true
  error.value = ''
  try {
    const result = await api.renderPreview(bookId.value)
    if (blobUrl.value) URL.revokeObjectURL(blobUrl.value)
    blobUrl.value = URL.createObjectURL(result.blob)
    pages.value = result.pages
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

onBeforeUnmount(() => {
  if (blobUrl.value) URL.revokeObjectURL(blobUrl.value)
})
</script>

<template>
  <section>
    <PageHeader
      eyebrow="预览"
      title="先看看，它作为一本书的样子。"
      description="封面、目录、章节，都是按印刷版式排的。现在还没有照片和页眉。"
    >
      <template #actions>
        <el-button type="primary" data-testid="render-preview" :loading="loading" @click="render">生成预览</el-button>
        <a v-if="blobUrl" :href="blobUrl" download="preview.pdf" data-testid="download-pdf">
          <el-button>下载 PDF</el-button>
        </a>
      </template>
    </PageHeader>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />

    <div v-if="pages" class="row" style="margin-bottom: 14px">
      <span class="muted" data-testid="preview-pages">共 {{ pages }} 页</span>
      <span class="spacer"></span>
      <span class="muted">170 × 240mm · 精装预览</span>
    </div>

    <div v-if="blobUrl" class="preview-frame">
      <iframe :src="blobUrl" title="PDF 预览"></iframe>
    </div>
    <EmptyState v-else title="还没有预览。" hint="先生成目录，再点「生成预览」。每次生成都会按当前版本重排。" />
  </section>
</template>
