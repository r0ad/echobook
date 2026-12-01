<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { Draft, DraftVersion, Story } from '../api/types'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const stories = ref<Story[]>([])
const storyId = ref((route.query.storyId as string) || '')
const draft = ref<Draft | null>(null)
const versions = ref<DraftVersion[]>([])
const generating = ref(false)
const error = ref('')

const selectedStory = computed(() => stories.value.find((item) => item.id === storyId.value))
const pendingCount = computed(() => draft.value?.paragraphs.filter((item) => item.needsConfirmation).length ?? 0)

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
    <PageHeader
      eyebrow="成稿"
      title="只整理，不创作。"
      description="每一段都能对回原话。没确认的地方会标出来，等你点头。"
    >
      <template #actions>
        <el-button @click="$router.push(`/books/${bookId}/preview`)">做成书看看</el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />

    <div class="card">
      <div class="row">
        <el-select v-model="storyId" placeholder="选一段讲述" size="large" style="min-width: 260px" @change="loadVersions">
          <el-option
            v-for="story in stories"
            :key="story.id"
            :label="story.content.slice(0, 24) + '…'"
            :value="story.id"
          />
        </el-select>
        <el-button type="primary" size="large" data-testid="generate-draft" :loading="generating" :disabled="!storyId" @click="generate">
          生成成稿
        </el-button>
        <span v-if="selectedStory" class="muted">原文 {{ selectedStory.wordCount }} 字</span>
      </div>
    </div>

    <div v-if="draft" class="draft-layout">
      <aside>
        <div class="section-label" style="margin-top: 0">版本</div>
        <div class="version-list">
          <button
            v-for="version in versions"
            :key="version.id"
            :class="['version-item', version.version === draft.version ? 'active' : '']"
            data-testid="draft-version"
            @click="selectVersion(version.version)"
          >
            <span>v{{ version.version }}</span>
            <span class="muted">{{ version.title }}</span>
          </button>
        </div>
        <p v-if="pendingCount" class="muted" style="margin-top: 12px">
          {{ pendingCount }} 段含未确认内容，已标 <span class="pending-tag">[待确认]</span>
        </p>
      </aside>

      <article class="card">
        <h2 class="draft-title">{{ draft.title }}</h2>
        <div v-for="paragraph in draft.paragraphs" :key="paragraph.orderNo" class="draft-paragraph" data-testid="draft-paragraph">
          <p>{{ paragraph.text }}</p>
          <div class="draft-quote" data-testid="draft-quote">出处：{{ paragraph.sourceQuote }}</div>
        </div>
      </article>
    </div>

    <EmptyState v-else title="还没有成稿。" hint="选一段讲述，生成第一版。之后每次修改都会留一个版本。" />
  </section>
</template>
