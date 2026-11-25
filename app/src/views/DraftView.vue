<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { Draft, DraftVersion, Story } from '../api/types'

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const stories = ref<Story[]>([])
const storyId = ref((route.query.storyId as string) || '')
const draft = ref<Draft | null>(null)
const versions = ref<DraftVersion[]>([])
const generating = ref(false)
const error = ref('')

const selectedStory = computed(() => stories.value.find((item) => item.id === storyId.value))

async function loadVersions() {
  if (!storyId.value) return
  versions.value = await api.listDrafts(storyId.value)
}

async function generate() {
  if (!storyId.value || generating.value) return
  generating.value = true
  error.value = ''
  try {
    draft.value = await api.generateDraft(storyId.value)
    await loadVersions()
    ElMessage.success('成稿已生成')
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    generating.value = false
  }
}

async function selectVersion(version: number) {
  const picked = versions.value.find((item) => item.version === version)
  if (!picked) return
  try {
    draft.value = await api.getDraft(picked.id)
  } catch (e) {
    error.value = (e as Error).message
  }
}

onMounted(async () => {
  try {
    stories.value = await api.listStories(bookId.value)
    if (!storyId.value && stories.value.length) storyId.value = stories.value[0].id
    if (storyId.value) {
      await loadVersions()
      if (versions.value.length) draft.value = await api.getDraft(versions.value[0].id)
    }
  } catch (e) {
    error.value = (e as Error).message
  }
})
</script>

<template>
  <section>
    <h1>成稿</h1>
    <p class="muted">只整理，不创作。每一段都能对回原话。</p>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />

    <div class="card">
      <div class="row">
        <el-select v-model="storyId" placeholder="选一段讲述" style="min-width: 260px" @change="loadVersions">
          <el-option
            v-for="story in stories"
            :key="story.id"
            :label="story.content.slice(0, 24) + '…'"
            :value="story.id"
          />
        </el-select>
        <el-button
          type="primary"
          data-testid="generate-draft"
          :loading="generating"
          :disabled="!storyId"
          @click="generate"
        >
          生成成稿
        </el-button>
      </div>
      <p v-if="selectedStory" class="muted">原文 {{ selectedStory.wordCount }} 字</p>
    </div>

    <template v-if="draft">
      <div class="row">
        <h2 style="margin-bottom: 0">{{ draft.title }}</h2>
        <span class="muted">v{{ draft.version }} · {{ draft.status }}</span>
      </div>
      <div class="row" style="margin-top: 6px">
        <el-button
          v-for="version in versions"
          :key="version.id"
          size="small"
          :type="version.version === draft.version ? 'primary' : 'default'"
          data-testid="draft-version"
          @click="selectVersion(version.version)"
        >
          v{{ version.version }}
        </el-button>
      </div>

      <article
        v-for="paragraph in draft.paragraphs"
        :key="paragraph.orderNo"
        class="card"
        data-testid="draft-paragraph"
      >
        <p style="margin-top: 0">{{ paragraph.text }}</p>
        <div class="quote" data-testid="draft-quote">出处：{{ paragraph.sourceQuote }}</div>
        <p v-if="paragraph.needsConfirmation" class="muted">这一段有未确认的内容，已标 [待确认]。</p>
      </article>
    </template>
    <el-empty v-else description="还没有成稿。选一段讲述，生成第一版。" />
  </section>
</template>
