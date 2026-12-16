<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import { useAuthStore } from '../stores/auth'
import { buildCaptureLink, formatInviteExpiry } from '../lib/guestCapture'
import type { ActiveCaptureInvite, Asset, Book, Story } from '../api/types'
import PageHeader from '../components/PageHeader.vue'
import EmptyState from '../components/EmptyState.vue'

interface PhotoItem {
  asset: Asset
  objectUrl: string | null
  state: 'loading' | 'ready' | 'failed'
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const bookId = computed(() => route.params.bookId as string)
const isOwner = computed(() => Boolean(book.value && auth.user && book.value.ownerId === auth.user.id))

const book = ref<Book | null>(null)
const stories = ref<Story[]>([])
const photos = ref<PhotoItem[]>([])
const photoError = ref('')
const photosListLoading = ref(false)
const content = ref('')
const loading = ref(false)
const saving = ref(false)
const uploading = ref(false)
const error = ref('')
let disposed = false
let loadGeneration = 0

const creatingInvite = ref(false)
const inviteLink = ref('')
const inviteExpiresAt = ref('')
const inviteError = ref('')
const copyHint = ref('')
const inviteLinkInput = ref<HTMLInputElement | null>(null)
const generatedInviteId = ref('')
const activeInvites = ref<ActiveCaptureInvite[]>([])
const invitesLoading = ref(false)
const inviteListError = ref('')
const revokingInviteId = ref('')
let inviteListGeneration = 0

const count = computed(() => content.value.replace(/\s/g, '').length)
const canSave = computed(() => count.value >= 20 && !saving.value)

function releasePhoto(photo: PhotoItem) {
  if (photo.objectUrl) {
    URL.revokeObjectURL(photo.objectUrl)
    photo.objectUrl = null
  }
}

function releasePhotos() {
  photos.value.forEach(releasePhoto)
  photos.value = []
}

function probeImage(url: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const image = new Image()
    image.onload = () => resolve()
    image.onerror = () => reject(new Error('图片无法解码'))
    image.src = url
  })
}

function isStale(photo: PhotoItem, generation: number) {
  return disposed || generation !== loadGeneration || !photos.value.includes(photo)
}

async function loadPhoto(photo: PhotoItem, generation = loadGeneration): Promise<Error | null> {
  if (isStale(photo, generation)) return new Error('照片已不在当前页面')
  releasePhoto(photo)
  photo.state = 'loading'
  let createdUrl = ''
  try {
    const blob = await api.assetBlob(photo.asset.url)
    if (isStale(photo, generation)) return new Error('照片已不在当前页面')
    createdUrl = URL.createObjectURL(blob)
    await probeImage(createdUrl)
    if (isStale(photo, generation)) {
      URL.revokeObjectURL(createdUrl)
      createdUrl = ''
      return new Error('照片已不在当前页面')
    }
    photo.objectUrl = createdUrl
    createdUrl = ''
    photo.state = 'ready'
    return null
  } catch (e) {
    if (createdUrl) {
      URL.revokeObjectURL(createdUrl)
      createdUrl = ''
    }
    if (!isStale(photo, generation)) {
      photo.objectUrl = null
      photo.state = 'failed'
    }
    return e instanceof Error ? e : new Error('图片无法解码')
  }
}

async function load() {
  const generation = ++loadGeneration
  loading.value = true
  photosListLoading.value = true
  error.value = ''
  photoError.value = ''
  releasePhotos()
  try {
    const [loadedBook, loadedStories] = await Promise.all([
      api.getBook(bookId.value),
      api.listStories(bookId.value),
    ])
    if (disposed || generation !== loadGeneration) return
    book.value = loadedBook
    stories.value = loadedStories
    if (isOwner.value) void loadInvites()
  } catch (e) {
    if (disposed || generation !== loadGeneration) return
    error.value = (e as Error).message
    photosListLoading.value = false
    return
  } finally {
    if (!disposed && generation === loadGeneration) loading.value = false
  }

  let loadedAssets: Asset[]
  try {
    const assets = await api.listAssets(bookId.value)
    if (disposed || generation !== loadGeneration) return
    if (!Array.isArray(assets)) throw new Error('照片列表格式错误')
    loadedAssets = assets
  } catch {
    if (disposed || generation !== loadGeneration) return
    photoError.value = '照片列表暂时无法加载，请刷新页面重试。'
    return
  } finally {
    if (!disposed && generation === loadGeneration) photosListLoading.value = false
  }

  const items: PhotoItem[] = loadedAssets.map((asset) => ({ asset, objectUrl: null, state: 'loading' }))
  photos.value = items
  // 必须从 photos.value 取回响应式代理再改状态，直接改原始 items 不会触发模板重绘。
  const results = await Promise.all(photos.value.map((photo) => loadPhoto(photo, generation)))
  if (disposed || generation !== loadGeneration) return
  if (results.some((failure) => failure !== null) && photos.value.some((photo) => photo.state === 'failed')) {
    photoError.value = '有照片暂时无法显示，请刷新页面重试。'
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
  if (!file || photosListLoading.value) return
  const generation = loadGeneration
  uploading.value = true
  error.value = ''
  try {
    const asset = await api.uploadAsset(bookId.value, file)
    if (disposed || generation !== loadGeneration) return
    const photo: PhotoItem = { asset, objectUrl: null, state: 'loading' }
    photos.value = [photo, ...photos.value]
    const failure = await loadPhoto(photos.value[0], generation)
    if (disposed || generation !== loadGeneration) return
    if (failure) {
      photoError.value = '照片加载失败，请刷新页面重试。'
      error.value = `照片已保存，但缩略图加载失败：${failure.message}`
      return
    }
    photoError.value = photos.value.some((item) => item.state === 'failed')
      ? '有照片暂时无法显示，请刷新页面重试。'
      : ''
    ElMessage.success('照片已上传')
  } catch (e) {
    if (disposed || generation !== loadGeneration) return
    error.value = (e as Error).message
  } finally {
    uploading.value = false
    input.value = ''
  }
}

function onPhotoError(photo: PhotoItem) {
  releasePhoto(photo)
  photo.state = 'failed'
  photoError.value = '有照片暂时无法显示，请刷新页面重试。'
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

async function createInvite() {
  if (creatingInvite.value) return
  creatingInvite.value = true
  inviteError.value = ''
  copyHint.value = ''
  try {
    const created = await api.createCaptureInvite(bookId.value)
    if (disposed) return
    inviteLink.value = buildCaptureLink(created.token, window.location.origin, window.location.pathname)
    inviteExpiresAt.value = formatInviteExpiry(created.expiresAt)
    generatedInviteId.value = created.id
    await loadInvites()
  } catch (e) {
    if (disposed) return
    inviteError.value = (e as Error).message || '讲述邀请暂时无法生成，请稍后再试。'
  } finally {
    creatingInvite.value = false
  }
}

async function loadInvites() {
  const generation = ++inviteListGeneration
  if (!isOwner.value) {
    activeInvites.value = []
    invitesLoading.value = false
    inviteListError.value = ''
    return
  }
  invitesLoading.value = true
  inviteListError.value = ''
  try {
    const result = await api.listCaptureInvites(bookId.value)
    if (disposed || generation !== inviteListGeneration) return
    activeInvites.value = Array.isArray(result.items) ? result.items : []
  } catch {
    if (disposed || generation !== inviteListGeneration) return
    inviteListError.value = '有效邀请暂时无法加载，请稍后重试。'
  } finally {
    if (!disposed && generation === inviteListGeneration) invitesLoading.value = false
  }
}

async function revokeInvite(invite: ActiveCaptureInvite) {
  if (revokingInviteId.value) return
  const expiry = formatInviteExpiry(invite.expiresAt)
  if (!window.confirm(`撤销后这个链接将立刻失效，已经收到的讲述不会删除。确认撤销有效期至 ${expiry} 的邀请吗？`)) return
  revokingInviteId.value = invite.id
  inviteError.value = ''
  try {
    await api.revokeCaptureInvite(bookId.value, invite.id)
    if (disposed) return
    activeInvites.value = activeInvites.value.filter((item) => item.id !== invite.id)
    if (generatedInviteId.value === invite.id) {
      inviteLink.value = ''
      inviteExpiresAt.value = ''
      generatedInviteId.value = ''
      copyHint.value = ''
    }
    ElMessage.success('邀请已撤销，链接已失效')
  } catch (e) {
    if (disposed) return
    inviteError.value = (e as Error).message || '邀请暂时无法撤销，请稍后再试。'
    await loadInvites()
  } finally {
    if (revokingInviteId.value === invite.id) revokingInviteId.value = ''
  }
}

async function copyInvite() {
  if (!inviteLink.value) return
  try {
    await navigator.clipboard.writeText(inviteLink.value)
    copyHint.value = '链接已复制，可以发给家人了。'
  } catch {
    copyHint.value = '请选中上面的链接手动复制。'
    await nextTick()
    inviteLinkInput.value?.select()
  }
}

function when(iso: string) {
  return new Date(iso).toLocaleString('zh-CN', { month: 'numeric', day: 'numeric', hour: '2-digit', minute: '2-digit' })
}

onMounted(load)
onBeforeUnmount(() => {
  disposed = true
  loadGeneration += 1
  inviteListGeneration += 1
  releasePhotos()
})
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
              <label class="el-button el-button--small" :class="{ 'is-loading': uploading, 'is-disabled': photosListLoading }">
                <input
                  data-testid="photo-input"
                  type="file"
                  accept="image/jpeg,image/png"
                  :disabled="photosListLoading || uploading"
                  style="display: none"
                  @change="onFile"
                />
                加一张照片
              </label>
            </div>
            <el-alert v-if="photoError" class="photo-error" data-testid="photo-error" type="warning" :title="photoError" :closable="false" show-icon />
            <div v-if="photos.length" class="photo-strip">
              <figure v-for="photo in photos" :key="photo.asset.id">
                <img
                  v-if="photo.objectUrl"
                  :src="photo.objectUrl"
                  :alt="photo.asset.filename"
                  data-testid="asset-thumb"
                  @error="onPhotoError(photo)"
                />
                <div v-else-if="photo.state === 'loading'" class="photo-loading" role="status" data-testid="asset-loading">
                  加载中…
                </div>
                <div v-else class="photo-failed" role="status" data-testid="asset-failed">暂时无法显示</div>
                <figcaption>{{ photo.asset.filename }}</figcaption>
              </figure>
            </div>
            <p v-else-if="photosListLoading" class="muted" data-testid="photo-list-loading">正在加载照片…</p>
            <p v-else class="muted">P1 先支持 JPEG/PNG，单张不超过 10MB。</p>
          </div>
        </div>

        <aside>
          <div v-if="isOwner" class="card invite-card" data-testid="capture-invite-card">
            <div class="card-head">
              <div>
                <h2>请家人来讲</h2>
                <p class="card-hint">生成一个 30 天有效的链接，家人不用注册或登录就能写下一段往事。</p>
              </div>
            </div>
            <el-button data-testid="create-capture-invite" :loading="creatingInvite" @click="createInvite">
              {{ inviteLink ? '换一个新链接' : '生成讲述邀请' }}
            </el-button>
            <el-alert v-if="inviteError" class="invite-error" type="error" :title="inviteError" :closable="false" show-icon />
            <div v-if="inviteLink" class="invite-result">
              <input
                ref="inviteLinkInput"
                data-testid="capture-invite-link"
                class="invite-link"
                readonly
                :value="inviteLink"
                aria-label="讲述邀请链接"
                @focus="($event.target as HTMLInputElement).select()"
              />
              <p class="muted">有效期至 {{ inviteExpiresAt }}。请把链接直接发给家人；离开本页后不会再次显示。</p>
              <el-button type="primary" data-testid="copy-capture-invite" @click="copyInvite">复制链接</el-button>
              <p v-if="copyHint" class="muted" role="status" data-testid="capture-invite-copy-hint">{{ copyHint }}</p>
            </div>
            <div data-testid="capture-invite-manager" style="margin-top: 14px">
              <p v-if="invitesLoading" class="muted" role="status" data-testid="capture-invites-loading">正在加载有效邀请…</p>
              <el-alert
                v-else-if="inviteListError"
                class="invite-error"
                data-testid="capture-invites-error"
                type="warning"
                :title="inviteListError"
                :closable="false"
                show-icon
              />
              <template v-else>
                <p v-if="activeInvites.length === 0" class="muted" data-testid="capture-invites-empty">当前没有有效邀请。</p>
                <template v-else>
                  <p class="card-hint" data-testid="active-capture-invites">有效邀请（{{ activeInvites.length }}）</p>
                  <ul style="list-style: none; padding: 0; margin: 8px 0 0; display: grid; gap: 8px">
                    <li
                      v-for="invite in activeInvites"
                      :key="invite.id"
                      :data-testid="`active-capture-invite-${invite.id}`"
                      style="display: flex; align-items: center; justify-content: space-between; gap: 8px"
                    >
                      <span class="muted">有效期至 {{ formatInviteExpiry(invite.expiresAt) }}</span>
                      <el-button
                        size="small"
                        text
                        type="danger"
                        :data-testid="`revoke-capture-invite-${invite.id}`"
                        :loading="revokingInviteId === invite.id"
                        :disabled="Boolean(revokingInviteId) && revokingInviteId !== invite.id"
                        @click="revokeInvite(invite)"
                      >
                        撤销
                      </el-button>
                    </li>
                  </ul>
                </template>
              </template>
            </div>
          </div>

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
