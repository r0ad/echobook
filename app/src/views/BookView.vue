<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { Asset, Book, Story } from '../api/types'
import PageHeader from '../components/PageHeader.vue'
import EmptyState from '../components/EmptyState.vue'

const route = useRoute()
const router = useRouter()
const bookId = computed(() => route.params.bookId as string)

const book = ref<Book | null>(null)
const stories = ref<Story[]>([])
const assets = ref<Asset[]>([])
const content = ref('')
const loading = ref(false)
const saving = ref(false)
const uploading = ref(false)
const error = ref('')

const count = computed(() => content.value.replace(/\s/g, '').length)
const canSave = computed(() => count.value >= 20 && !saving.value)

async function load() {
  loading.value = true
  error.value = ''
  try {
    book.value = await api.getBook(bookId.value)
    stories.value = await api.listStories(bookId.value)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

async function save() {
  if (!canSave.value) return
  saving.value = true
  error.value = ''
  try {
    const story = await api.addStory(bookId.value, content.value.trim())
    stories.value = [story, ...stories.value]
    content.value = ''
    ElMessage.success('写好了，已经收进书里')
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    saving.value = false
  }
}

async function onFile(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  uploading.value = true
  error.value = ''
  try {
    const asset = await api.uploadAsset(bookId.value, file)
    assets.value = [asset, ...assets.value]
    ElMessage.success('照片已上传')
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    uploading.value = false
    input.value = ''
  }
}

async function extract(story: Story) {
  error.value = ''
  try {
    await api.extractMemories(story.id)
    ElMessage.success('已抽出候选记忆')
    router.push(`/books/${bookId.value}/memory`)
  } catch (e) {
    error.value = (e as Error).message
  }
}

function when(iso: string) {
  return new Date(iso).toLocaleString('zh-CN', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit' })
}

onMounted(load)
</script>

<template>
  <section>
    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />
    <div v-if="loading" class="muted">正在打开…</div>
    <template v-else-if="book">
      <PageHeader :eyebrow="`${stories.length} 段讲述`" :title="book.title" :description="book.subtitle || '口述回忆录'">
        <template #actions>
          <el-button @click="router.push(`/books/${bookId}/conversation`)">去追问</el-button>
          <el-button type="primary" @click="router.push(`/books/${bookId}/outline`)">整理成书</el-button>
        </template>
      </PageHeader>

      <div class="capture-layout">
        <div>
          <div class="card">
            <div class="card-head">
              <div>
                <h2>写一段</h2>
                <p class="card-hint">想到哪儿就写到哪儿。一句话也行，先写下来。</p>
              </div>
            </div>
            <el-input
              v-model="content"
              data-testid="story-input"
              type="textarea"
              :rows="7"
              maxlength="5000"
              show-word-limit
              resize="vertical"
              placeholder="比如：小时候最难忘的事，是跟着父亲去城南电影院。那天下着小雨，他把外套披在我身上。"
            />
            <div class="row" style="margin-top: 12px">
              <span class="muted" data-testid="story-count">{{ count }} 字（至少 20 字）</span>
              <span class="spacer"></span>
              <el-button type="primary" data-testid="save-story" :disabled="!canSave" :loading="saving" @click="save">
                写好了
              </el-button>
            </div>
          </div>

          <div class="card">
            <div class="card-head">
              <div>
                <h2>照片</h2>
                <p class="card-hint">一张老照片，常常比一段话更能把人带回那个下午。</p>
              </div>
              <label class="el-button el-button--small" :class="{ 'is-loading': uploading }">
                <input data-testid="photo-input" type="file" accept="image/jpeg,image/png" style="display: none" @change="onFile" />
                加一张照片
              </label>
            </div>
            <div v-if="assets.length" class="photo-strip">
              <figure v-for="asset in assets" :key="asset.id">
                <img :src="api.assetUrl(asset.url)" :alt="asset.filename" data-testid="asset-thumb" />
                <figcaption>{{ asset.filename }}</figcaption>
              </figure>
            </div>
            <p v-else class="muted">P1 先支持 JPEG/PNG，单张不超过 10MB。</p>
          </div>
        </div>

        <aside>
          <div class="card">
            <div class="card-head">
              <div>
                <h2>篇目</h2>
                <p class="card-hint">已经收进书里的讲述。</p>
              </div>
              <span class="muted" data-testid="story-total">{{ stories.length }} 段</span>
            </div>

            <EmptyState v-if="stories.length === 0" title="还没有篇目。" hint="写下第一段，它就会出现在这里。" />

            <div v-else>
              <article v-for="story in stories" :key="story.id" class="story-item" data-testid="story-item">
                <p class="story-text">{{ story.content }}</p>
                <div class="story-foot">
                  <span>{{ story.wordCount }} 字 · {{ when(story.createdAt) }}</span>
                  <span class="spacer"></span>
                </div>
                <div class="row" style="margin-top: 8px">
                  <el-button size="small" @click="router.push(`/books/${bookId}/conversation?storyId=${story.id}`)">去追问</el-button>
                  <el-button size="small" data-testid="extract-memory" @click="extract(story)">抽记忆</el-button>
                  <el-button size="small" type="primary" @click="router.push(`/books/${bookId}/draft?storyId=${story.id}`)">
                    生成成稿
                  </el-button>
                </div>
              </article>
            </div>
          </div>
        </aside>
      </div>
    </template>
  </section>
</template>
