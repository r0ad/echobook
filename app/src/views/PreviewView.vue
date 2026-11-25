<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api/client'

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
    <h1>预览</h1>
    <p class="muted">封面、目录、章节，先看看它作为一本书的样子。</p>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />

    <div class="card">
      <div class="row">
        <el-button type="primary" data-testid="render-preview" :loading="loading" @click="render">
          生成预览
        </el-button>
        <span v-if="pages" class="muted" data-testid="preview-pages">共 {{ pages }} 页</span>
        <span class="spacer"></span>
        <a v-if="blobUrl" :href="blobUrl" download="preview.pdf" data-testid="download-pdf">
          <el-button size="small">下载 PDF</el-button>
        </a>
      </div>
    </div>

    <div v-if="blobUrl" class="card" style="padding: 0; overflow: hidden">
      <iframe :src="blobUrl" title="PDF 预览" style="width: 100%; height: 70vh; border: 0"></iframe>
    </div>
    <el-empty v-else description="还没有预览。先生成目录，再点「生成预览」。" />
  </section>
</template>
