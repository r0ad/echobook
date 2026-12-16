<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import { useAuthStore } from '../stores/auth'
import { buildCaptureLink, formatInviteExpiry } from '../lib/guestCapture'
import type { ActiveCaptureInvite, Asset, Book, Story } from '../api/types'
import PageHeader from '../components/PageHeader.vue'
import EmptyState from '../components/EmptyState.vue'
import {
  clearDraft,
  clearPending,
  enqueuePending,
  isNetworkFailure,
  listPending,
  loadDraft,
  saveDraft,
} from '../lib/offlineStories'
import { listQueuedPhotos, queuePhoto, removeQueuedPhoto } from '../lib/offlinePhotos'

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
const exporting = ref(false)
const error = ref('')
const online = ref(typeof navigator === 'undefined' ? true : navigator.onLine)
const pendingCount = ref(0)
const pendingPhotoCount = ref(0)
const draftSaved = ref(false)
let flushing = false
let flushingPhotos = false
let draftReady = false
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
const isOwner = computed(() => book.value?.role === 'owner')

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
  const idempotencyKey = crypto.randomUUID()
  try {
    const story = await api.addStory(bookId.value, content.value.trim(), idempotencyKey)
    stories.value = [story, ...stories.value]
    content.value = ''
    clearDraft(localStorage, bookId.value)
    draftSaved.value = false
    ElMessage.success('写好了，已经收进书里')
  } catch (e) {
    if (isNetworkFailure(e, navigator.onLine)) {
      enqueuePending(
        localStorage,
        bookId.value,
        content.value.trim(),
        () => idempotencyKey,
      )
      clearDraft(localStorage, bookId.value)
      content.value = ''
      draftSaved.value = false
      pendingCount.value = listPending(localStorage, bookId.value).length
      ElMessage.info('先存在这台设备上，网络恢复后会自动收进书里')
    } else {
      error.value = (e as Error).message
    }
  } finally {
    saving.value = false
  }
}

async function flushPending() {
  if (flushing || !navigator.onLine || !bookId.value) return
  flushing = true
  try {
    for (const item of listPending(localStorage, bookId.value)) {
      if (!navigator.onLine) break
      try {
        const story = await api.addStory(bookId.value, item.content, item.id)
        stories.value = [story, ...stories.value.filter((existing) => existing.id !== story.id)]
        clearPending(localStorage, bookId.value, item.id)
        ElMessage.success('离线讲述已收进书里')
      } catch (e) {
        if (isNetworkFailure(e, navigator.onLine)) break
        // 服务端明确拒绝（例如超长）时退回编辑框，不无限重试。
        clearPending(localStorage, bookId.value, item.id)
        const current = loadDraft(localStorage, bookId.value)
        const restored = current ? `${item.content}\n\n${current}` : item.content
        saveDraft(localStorage, bookId.value, restored)
        if (!content.value) content.value = restored
        error.value = (e as Error).message
      }
    }
  } finally {
    pendingCount.value = listPending(localStorage, bookId.value).length
    flushing = false
  }
}

function onOnline() {
  online.value = true
  void flushPending()
  void flushPendingPhotos()
}

function onOffline() {
  online.value = false
}

async function refreshPendingPhotos() {
  try {
    pendingPhotoCount.value = (await listQueuedPhotos(bookId.value)).length
  } catch {
    pendingPhotoCount.value = 0
  }
}

async function flushPendingPhotos() {
  if (flushingPhotos || !navigator.onLine || !bookId.value) return
  flushingPhotos = true
  let uploadedAny = false
  try {
    let queued = []
    try {
      queued = await listQueuedPhotos(bookId.value)
    } catch {
      return
    }
    for (const item of queued) {
      if (!navigator.onLine || disposed) break
      try {
        await api.uploadAsset(bookId.value, item.file, item.id)
        await removeQueuedPhoto(item.id)
        uploadedAny = true
      } catch (e) {
        if (isNetworkFailure(e, navigator.onLine)) break
        // 服务端明确拒绝（格式或大小）的文件不再重试，提示用户重新选择。
        await removeQueuedPhoto(item.id)
        photoError.value = `有离线照片未能保存：${(e as Error).message}`
      }
    }
  } finally {
    await refreshPendingPhotos()
    flushingPhotos = false
  }
  if (uploadedAny && !disposed) {
    ElMessage.success('离线照片已上传')
    await load()
  }
}

async function onFile(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file || photosListLoading.value) return
  const generation = loadGeneration
  const idempotencyKey = crypto.randomUUID()
  uploading.value = true
  error.value = ''
  try {
    if (!navigator.onLine) {
      await queuePhoto(bookId.value, file, idempotencyKey)
      await refreshPendingPhotos()
      ElMessage.info('照片先存在这台设备上，网络恢复后自动上传')
      return
    }
    const asset = await api.uploadAsset(bookId.value, file, idempotencyKey)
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
    if (isNetworkFailure(e, navigator.onLine)) {
      try {
        await queuePhoto(bookId.value, file, idempotencyKey)
        await refreshPendingPhotos()
        ElMessage.info('网络不可用，照片已先存在这台设备上')
      } catch {
        error.value = (e as Error).message
      }
    } else {
      error.value = (e as Error).message
    }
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

watch(content, (value) => {
  if (!draftReady || !bookId.value) return
  saveDraft(localStorage, bookId.value, value)
  draftSaved.value = value.length > 0
})

async function trashBook() {
  if (!book.value) return
  try {
    await ElMessageBox.confirm(
      `《${book.value.title}》会移入回收站，家人暂时看不到它。30 天内可由你在书架恢复，到期后才会永久清除讲述、照片、记忆和成稿。`,
      '移到回收站',
      { type: 'warning', confirmButtonText: '移到回收站', cancelButtonText: '再想想' },
    )
  } catch {
    return
  }
  error.value = ''
  try {
    await api.trashBook(bookId.value)
    ElMessage.success('已移到回收站，30 天内可以恢复')
    await router.push('/')
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function exportArchive() {
  if (!book.value || exporting.value) return
  exporting.value = true
  error.value = ''
  try {
    const archive = await api.exportArchive(bookId.value)
    const url = URL.createObjectURL(archive)
    const link = document.createElement('a')
    link.href = url
    link.download = `echobook-${book.value.title}.echobook`
    link.click()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
    ElMessage.success('档案包已导出，包含照片与文稿')
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    exporting.value = false
  }
}

onMounted(async () => {
  window.addEventListener('online', onOnline)
  window.addEventListener('offline', onOffline)
  await load()
  if (!bookId.value) return
  pendingCount.value = listPending(localStorage, bookId.value).length
  await refreshPendingPhotos()
  if (!content.value) {
    const restored = loadDraft(localStorage, bookId.value)
    if (restored) {
      content.value = restored
      ElMessage.info('已恢复上次没写完的草稿')
    }
  }
  draftReady = true
  draftSaved.value = content.value.length > 0
  void flushPending()
  void flushPendingPhotos()
})
onBeforeUnmount(() => {
  disposed = true
  loadGeneration += 1
  window.removeEventListener('online', onOnline)
  window.removeEventListener('offline', onOffline)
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
          <el-button data-testid="open-members" @click="router.push(`/books/${bookId}/members`)">一起写</el-button>
          <el-button data-testid="export-book" :loading="exporting" title="下载包含照片原件与文字文稿的档案包" @click="exportArchive">导出档案包</el-button>
          <el-button v-if="isOwner" type="danger" plain data-testid="trash-book" @click="trashBook">移到回收站</el-button>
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
              <span v-if="!online" class="muted" data-testid="offline-status">当前离线，内容会先存在这台设备上</span>
              <span v-else-if="draftSaved" class="muted" data-testid="draft-status">草稿已保存在本机</span>
              <span v-if="pendingCount > 0" class="muted" data-testid="pending-count">
                {{ pendingCount }} 段等待网络恢复后保存
              </span>
              <span v-if="pendingPhotoCount > 0" class="muted" data-testid="pending-photo-count">
                {{ pendingPhotoCount }} 张照片等待网络恢复后上传
              </span>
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
