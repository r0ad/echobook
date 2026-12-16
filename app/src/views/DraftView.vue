<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ApiError, api, apiBaseUrl } from '../api/client'
import type { Draft, DraftFact, DraftVersion, FinalStatus, ParagraphRevision, ShareLinkSummary, Story } from '../api/types'
import { resolveShareUrl } from '../lib/shareLink'
import {
  isDraftSelected,
  needsPendingAcknowledgement,
  toRevisePayload,
} from '../lib/finalSelection'
import { factStatusLabel, factStatusTagType, factTypeLabel, pendingFacts } from '../lib/draftFacts'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const stories = ref<Story[]>([])
const storyId = ref((route.query.storyId as string) || '')
const draft = ref<Draft | null>(null)
const versions = ref<DraftVersion[]>([])
const final = ref<FinalStatus | null>(null)
const activeTab = ref('drafts')
const ackPending = ref(false)
const generating = ref(false)
const confirmingDraft = ref(false)
const confirmingOriginal = ref(false)
const editing = ref(false)
const editTitle = ref('')
const editParagraphs = ref<ParagraphRevision[]>([])
const editError = ref('')
const editConflict = ref(false)
const saving = ref(false)
const resolvingFactKey = ref('')
const sharing = ref(false)
const shareUrl = ref('')
const shareExpiresAt = ref('')
const shareId = ref('')
const shareLinks = ref<ShareLinkSummary[]>([])
const error = ref('')
let loadSeq = 0
let selectSeq = 0

const selectedStory = computed(() => stories.value.find((item) => item.id === storyId.value))
const pendingCount = computed(() => draft.value?.paragraphs.filter((item) => item.needsConfirmation).length ?? 0)
const pendingFactCount = computed(() => (draft.value ? pendingFacts(draft.value) : 0))
const draftConfirmed = computed(() => isDraftSelected(final.value, draft.value?.id))
const originalConfirmed = computed(() => Boolean(final.value?.confirmed && final.value.source === 'ORIGINAL'))
const unavailableDraftFinal = computed(() => Boolean(final.value && !final.value.confirmed && final.value.source === 'DRAFT'))
const requiresAcknowledgement = computed(() => needsPendingAcknowledgement(draft.value))
const isLatestDraft = computed(() => Boolean(draft.value && versions.value[0]?.id === draft.value.id))
const confirmedDraftVersion = computed(() => {
  if (!final.value?.confirmed || final.value.source !== 'DRAFT') return null
  return versions.value.find((item) => item.id === final.value?.draftId) ?? null
})
const confirmedDraftTitle = computed(() => {
  if (confirmedDraftVersion.value) return confirmedDraftVersion.value.title
  if (isDraftSelected(final.value, draft.value?.id) && draft.value) return draft.value.title
  return ''
})
const draftNotSelectedHint = computed(() => {
  if (!draft.value) return ''
  if (final.value?.confirmed && final.value.source === 'DRAFT') {
    return `这份草稿尚未入书；预览仍使用已确认的 v${final.value.draftVersion}，确认当前版本后才会替换。`
  }
  if (final.value?.confirmed && final.value.source === 'ORIGINAL') {
    return '这份草稿尚未入书，做成书时会按已确认的讲述原话排版。'
  }
  if (unavailableDraftFinal.value) return '此前确认的成稿已不可用，请重新确认。'
  return '这份草稿尚未入书，做成书时会暂按讲述原话排版。'
})
const canConfirmDraft = computed(
  () =>
    Boolean(draft.value) &&
    !confirmingDraft.value &&
    pendingFactCount.value === 0 &&
    (!requiresAcknowledgement.value || ackPending.value),
)

function formatTime(value: string | null): string {
  if (!value) return ''
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false })
}

async function createShareLink() {
  if (!draft.value || sharing.value) return
  sharing.value = true
  error.value = ''
  try {
    const created = await api.createShareLink(bookId.value, draft.value.id)
    shareId.value = created.id
    shareUrl.value = resolveShareUrl(created.url, apiBaseUrl(), window.location.origin)
    shareExpiresAt.value = formatTime(created.expiresAt)
    await loadShareLinks()
    try {
      await navigator.clipboard.writeText(shareUrl.value)
      ElMessage.success('只读分享链接已生成并复制，7 天内有效')
    } catch {
      ElMessage.success('只读分享链接已生成，7 天内有效')
    }
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    sharing.value = false
  }
}

async function revokeShareLink() {
  if (!shareId.value || !window.confirm('撤销后，已发出的这条只读链接将立即失效。确定撤销？')) return
  try {
    await api.revokeShareLink(bookId.value, shareId.value)
    shareId.value = ''
    shareUrl.value = ''
    shareExpiresAt.value = ''
    await loadShareLinks()
    ElMessage.success('分享链接已撤销')
  } catch (e) {
    ElMessage.error((e as Error).message || '撤销失败')
  }
}

async function loadShareLinks() {
  try {
    shareLinks.value = await api.listShareLinks(bookId.value)
  } catch {
    shareLinks.value = []
  }
}

async function revokeShareById(id: string) {
  if (!window.confirm('撤销后，这条只读链接将立即失效。确定撤销？')) return
  try {
    await api.revokeShareLink(bookId.value, id)
    if (shareId.value === id) {
      shareId.value = ''
      shareUrl.value = ''
      shareExpiresAt.value = ''
    }
    await loadShareLinks()
    ElMessage.success('分享链接已撤销')
  } catch (e) {
    ElMessage.error((e as Error).message || '撤销失败')
  }
}

function shareStatus(item: ShareLinkSummary) {
  if (item.revokedAt) return '已撤销'
  return new Date(item.expiresAt).getTime() <= Date.now() ? '已过期' : '有效'
}

function clearEditState() {
  editing.value = false
  editTitle.value = ''
  editParagraphs.value = []
  editError.value = ''
  editConflict.value = false
}

function startEdit() {
  if (!draft.value || !isLatestDraft.value || saving.value) return
  editTitle.value = draft.value.title
  editParagraphs.value = [...draft.value.paragraphs]
    .sort((left, right) => left.orderNo - right.orderNo)
    .map((paragraph) => ({ text: paragraph.text, sourceQuote: paragraph.sourceQuote }))
  editError.value = ''
  editConflict.value = false
  editing.value = true
}

function cancelEdit() {
  if (saving.value) return
  clearEditState()
}

function addParagraph() {
  if (saving.value) return
  editParagraphs.value.push({ text: '', sourceQuote: '' })
}

function removeParagraph(index: number) {
  if (saving.value) return
  editParagraphs.value.splice(index, 1)
}

async function refreshForStory() {
  const seq = ++loadSeq
  selectSeq++
  const sid = storyId.value
  clearEditState()
  draft.value = null
  versions.value = []
  final.value = null
  ackPending.value = false
  if (!sid) return
  try {
    const [loadedVersions, loadedFinals] = await Promise.all([
      api.listDrafts(sid),
      api.listFinals(bookId.value),
    ])
    if (seq !== loadSeq || sid !== storyId.value) return
    versions.value = loadedVersions
    final.value = loadedFinals.find((item) => item.storyId === sid) ?? null
    if (versions.value.length) {
      const latest = await api.getDraft(versions.value[0].id)
      if (seq !== loadSeq || sid !== storyId.value) return
      draft.value = latest
    }
  } catch (e) {
    if (seq === loadSeq) error.value = (e as Error).message
  }
}

async function generate() {
  if (!storyId.value || generating.value || editing.value) return
  generating.value = true
  error.value = ''
  try {
    const sid = storyId.value
    const generated = await api.generateDraft(sid)
    if (sid !== storyId.value) return
    draft.value = generated
    ackPending.value = false
    await refreshForStory()
    ElMessage.success('成稿已生成')
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    generating.value = false
  }
}

async function selectVersion(version: number) {
  if (editing.value) return
  const picked = versions.value.find((item) => item.version === version)
  if (!picked) return
  const seq = ++selectSeq
  const sid = storyId.value
  try {
    const loaded = await api.getDraft(picked.id)
    if (seq !== selectSeq || sid !== storyId.value) return
    draft.value = loaded
    ackPending.value = false
  } catch (e) {
    if (sid === storyId.value) error.value = (e as Error).message
  }
}

async function saveRevision() {
  if (!draft.value || saving.value) return
  saving.value = true
  editError.value = ''
  editConflict.value = false
  const sid = storyId.value
  try {
    const revised = await api.reviseDraft(
      bookId.value,
      draft.value.id,
      toRevisePayload(draft.value, editTitle.value, editParagraphs.value),
    )
    if (sid !== storyId.value) return
    draft.value = revised
    ackPending.value = false
    clearEditState()
    // 列表刷新失败时也不能把刚保存的最新版继续当旧版只读。
    versions.value = [revised, ...versions.value.filter((item) => item.id !== revised.id)].sort(
      (a, b) => b.version - a.version,
    )
    try {
      const loadedVersions = await api.listDrafts(sid)
      if (sid === storyId.value) versions.value = loadedVersions
    } catch {
      if (sid === storyId.value) ElMessage.warning('新版本已保存，版本列表暂未刷新')
    }
    ElMessage.success('新版本已保存，确认后才会入书')
  } catch (e) {
    if (sid !== storyId.value) return
    if (!editing.value) {
      error.value = (e as Error).message
      return
    }
    const apiError = e instanceof ApiError ? e : null
    editError.value = (e as Error).message || '保存失败，请稍后重试'
    editConflict.value = apiError?.code === 'EB-40902'
  } finally {
    saving.value = false
  }
}

async function reloadDraft() {
  error.value = ''
  clearEditState()
  ackPending.value = false
  await refreshForStory()
}

async function resolveFact(
  action: 'confirm' | 'correct' | 'remove',
  fact: DraftFact,
) {
  if (!draft.value || !isLatestDraft.value || resolvingFactKey.value) return
  let correctedText: string | undefined
  if (action === 'correct') {
    try {
      const { value } = await ElMessageBox.prompt(
        '按讲述原话修改这句事实，不要补入原话里没有的信息。保存后会生成新版本并重新核对。',
        '更正事实',
        {
          inputValue: fact.value,
          confirmButtonText: '保存更正',
          cancelButtonText: '取消',
          inputValidator: (input: string) => (input && input.trim() ? true : '请输入更正后的内容'),
        },
      )
      correctedText = value.trim()
    } catch {
      return
    }
  } else if (action === 'remove') {
    try {
      await ElMessageBox.confirm(
        '会删去这一事实所在的整段，并生成新版本。其他段落不会改动，旧版本仍保留。',
        '删去段落',
        { confirmButtonText: '删去段落', cancelButtonText: '取消', type: 'warning' },
      )
    } catch {
      return
    }
  }
  const sid = storyId.value
  resolvingFactKey.value = `${fact.id}:${action}`
  error.value = ''
  try {
    const revised = await api.resolveDraftFact(draft.value.id, {
      factId: fact.id,
      action,
      correctedText,
      baseVersion: draft.value.version,
    })
    if (sid !== storyId.value) return
    draft.value = revised
    ackPending.value = false
    versions.value = [revised, ...versions.value.filter((item) => item.id !== revised.id)].sort(
      (a, b) => b.version - a.version,
    )
    const messages = { confirm: '已确认这条事实', correct: '已更正并生成新版本', remove: '已删去段落并生成新版本' }
    ElMessage.success(messages[action])
    try {
      const loadedVersions = await api.listDrafts(sid)
      if (sid === storyId.value) versions.value = loadedVersions
    } catch {
      if (sid === storyId.value) ElMessage.warning('新版本已保存，版本列表暂未刷新')
    }
  } catch (e) {
    if (sid === storyId.value) error.value = (e as Error).message
  } finally {
    resolvingFactKey.value = ''
  }
}

async function confirmDraft() {
  if (!draft.value || confirmingDraft.value) return
  if (requiresAcknowledgement.value && !ackPending.value) return
  confirmingDraft.value = true
  error.value = ''
  const sid = storyId.value
  const draftId = draft.value.id
  try {
    const confirmed = await api.confirmFinal(bookId.value, sid, { source: 'DRAFT', draftId })
    if (sid !== storyId.value) return
    final.value = confirmed
    ackPending.value = false
    ElMessage.success('已确认这份草稿入书')
  } catch (e) {
    if (sid === storyId.value) error.value = (e as Error).message
  } finally {
    confirmingDraft.value = false
  }
}

async function confirmOriginal() {
  if (!storyId.value || confirmingOriginal.value) return
  confirmingOriginal.value = true
  error.value = ''
  const sid = storyId.value
  try {
    const confirmed = await api.confirmFinal(bookId.value, sid, { source: 'ORIGINAL' })
    if (sid !== storyId.value) return
    final.value = confirmed
    ackPending.value = false
    ElMessage.success('已确认使用讲述原话')
  } catch (e) {
    if (sid === storyId.value) error.value = (e as Error).message
  } finally {
    confirmingOriginal.value = false
  }
}

async function changeStory() {
  error.value = ''
  activeTab.value = 'drafts'
  await refreshForStory()
}

onMounted(async () => {
  try {
    stories.value = await api.listStories(bookId.value)
    if (!storyId.value && stories.value.length) storyId.value = stories.value[0].id
    if (storyId.value) await refreshForStory()
    await loadShareLinks()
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
        <el-select
          v-model="storyId"
          placeholder="选一段讲述"
          size="large"
          style="min-width: 260px"
          :disabled="editing"
          @change="changeStory"
        >
          <el-option
            v-for="story in stories"
            :key="story.id"
            :label="story.content.slice(0, 24) + '…'"
            :value="story.id"
          />
        </el-select>
        <el-button
          type="primary"
          size="large"
          data-testid="generate-draft"
          :loading="generating"
          :disabled="!storyId || editing"
          @click="generate"
        >
          生成成稿
        </el-button>
        <span v-if="selectedStory" class="muted">原文 {{ selectedStory.wordCount }} 字</span>
      </div>
    </div>

    <el-tabs v-model="activeTab" class="finals-tabs">
      <el-tab-pane label="候选草稿" name="drafts">
        <div v-if="draft" class="draft-layout">
          <aside>
            <div class="section-label" style="margin-top: 0">版本</div>
            <div class="version-list">
              <button
                v-for="version in versions"
                :key="version.id"
                :class="['version-item', version.version === draft.version ? 'active' : '']"
                data-testid="draft-version"
                :disabled="editing"
                @click="selectVersion(version.version)"
              >
                <span>v{{ version.version }}</span>
                <span class="muted">{{ version.title }}</span>
              </button>
            </div>
            <p v-if="pendingCount" class="muted" style="margin-top: 12px">
              {{ pendingCount }} 段含未确认内容，已标 <span class="pending-tag">[待确认]</span>
            </p>
            <p v-if="pendingFactCount" class="muted" data-testid="pending-fact-count">
              {{ pendingFactCount }} 条事实等你核对后才能确认入书
            </p>
          </aside>

          <article class="card">
            <template v-if="editing">
              <div class="draft-editor">
                <div class="section-label" style="margin-top: 0">编辑新版</div>
                <label class="editor-field">
                  <span>标题</span>
                  <el-input v-model="editTitle" data-testid="draft-edit-title" maxlength="80" />
                </label>
                <div v-for="(paragraph, index) in editParagraphs" :key="index" class="draft-edit-block">
                  <div class="draft-edit-head">
                    <span class="muted">第 {{ index + 1 }} 段</span>
                    <el-button text size="small" data-testid="draft-edit-remove" @click="removeParagraph(index)">
                      删除这一段
                    </el-button>
                  </div>
                  <label class="editor-field">
                    <span>正文</span>
                    <el-input
                      v-model="paragraph.text"
                      type="textarea"
                      :autosize="{ minRows: 3, maxRows: 8 }"
                      data-testid="draft-edit-text"
                    />
                  </label>
                  <label class="editor-field">
                    <span>出处（必须能在讲述原话中找到）</span>
                    <el-input v-model="paragraph.sourceQuote" data-testid="draft-edit-quote" />
                  </label>
                </div>
                <div class="draft-edit-actions">
                  <el-button data-testid="draft-edit-add" @click="addParagraph">添加一段</el-button>
                  <el-button
                    type="primary"
                    data-testid="save-draft-revision"
                    :loading="saving"
                    @click="saveRevision"
                  >
                    保存为新版本
                  </el-button>
                  <el-button data-testid="cancel-draft-edit" :disabled="saving" @click="cancelEdit">取消</el-button>
                </div>
                <el-alert
                  v-if="editError"
                  class="error"
                  type="error"
                  :title="editError"
                  show-icon
                  :closable="false"
                  data-testid="draft-edit-error"
                />
                <div v-if="editConflict" class="draft-conflict">
                  <span class="muted">你的修改还在编辑框里，尚未保存。</span>
                  <el-button data-testid="reload-draft" :disabled="saving" @click="reloadDraft">
                    重新载入最新版本
                  </el-button>
                </div>
              </div>
            </template>
            <template v-else>
              <div class="draft-detail-head">
                <div class="draft-final-state">
                  <el-tag v-if="draftConfirmed" type="success" effect="light" data-testid="draft-confirmed-badge">
                    当前已确认入书
                  </el-tag>
                  <span v-else class="muted" data-testid="draft-not-selected-hint">{{ draftNotSelectedHint }}</span>
                </div>
                <div class="draft-edit-entry">
                  <el-button size="small" data-testid="edit-draft" :disabled="!isLatestDraft" @click="startEdit">
                    编辑成稿
                  </el-button>
                  <span v-if="!isLatestDraft" class="muted" data-testid="draft-readonly-hint">
                    历史上版本只读，请切到最新版再编辑
                  </span>
                </div>
              </div>
              <h2 class="draft-title" data-testid="draft-title">{{ draft.title }}</h2>
              <el-alert
                v-if="pendingFactCount"
                type="warning"
                :closable="false"
                show-icon
                data-testid="pending-facts-banner"
                :title="`这一版有 ${pendingFactCount} 条事实需要你逐条核对`"
                description="原话里找不到依据或有冲突的地方不会写进书。请逐条确认、更正，或删去对应段落。"
                style="margin-bottom: 16px"
              />
              <div
                v-for="paragraph in draft.paragraphs"
                :key="paragraph.orderNo"
                class="draft-paragraph"
                data-testid="draft-paragraph"
              >
                <p>{{ paragraph.text }}</p>
                <div class="draft-quote" data-testid="draft-quote">出处：{{ paragraph.sourceQuote }}</div>
                <div v-if="paragraph.facts?.length" class="draft-facts" data-testid="draft-facts">
                  <div
                    v-for="fact in paragraph.facts"
                    :key="fact.id"
                    class="draft-fact-row"
                    data-testid="draft-fact"
                  >
                    <div>
                      <el-tag size="small" :type="factStatusTagType(fact.status)" effect="light">
                        {{ factTypeLabel(fact.type) }} · {{ fact.value }}
                      </el-tag>
                      <span class="muted" style="margin-left: 8px">{{ factStatusLabel(fact.status) }}</span>
                      <span v-if="fact.evidence" class="muted" style="margin-left: 8px">
                        原话依据：{{ fact.evidence }}
                      </span>
                    </div>
                    <div v-if="fact.resolution === 'PENDING'" class="draft-fact-actions">
                      <el-button
                        size="small"
                        type="primary"
                        plain
                        data-testid="fact-confirm"
                        :loading="resolvingFactKey === `${fact.id}:confirm`"
                        :disabled="!isLatestDraft || (!!resolvingFactKey && resolvingFactKey !== `${fact.id}:confirm`)"
                        @click="resolveFact('confirm', fact)"
                      >
                        原话无误，确认
                      </el-button>
                      <el-button
                        size="small"
                        data-testid="fact-correct"
                        :loading="resolvingFactKey === `${fact.id}:correct`"
                        :disabled="!isLatestDraft || !!resolvingFactKey"
                        @click="resolveFact('correct', fact)"
                      >
                        更正
                      </el-button>
                      <el-button
                        size="small"
                        type="danger"
                        plain
                        data-testid="fact-remove"
                        :loading="resolvingFactKey === `${fact.id}:remove`"
                        :disabled="!isLatestDraft || !!resolvingFactKey"
                        @click="resolveFact('remove', fact)"
                      >
                        删去这段
                      </el-button>
                    </div>
                    <el-tag v-else size="small" type="success" effect="plain">
                      {{ fact.resolution === 'CONFIRMED' ? '已确认' : fact.resolution === 'CORRECTED' ? '已更正' : '已删去' }}
                    </el-tag>
                  </div>
                </div>
              </div>
              <div class="draft-confirm-box">
                <p v-if="pendingFactCount" class="muted" data-testid="facts-block-confirm-note">
                  还有 {{ pendingFactCount }} 条事实未核对，核对完成后才能确认入书。
                </p>
                <label v-if="requiresAcknowledgement" class="draft-ack">
                  <input v-model="ackPending" type="checkbox" data-testid="ack-pending-confirmations" />
                  <span>已对照原话核对这一版</span>
                </label>
                <p
                  v-if="requiresAcknowledgement"
                  class="muted ack-pending-note"
                  style="margin: 8px 0 0"
                  data-testid="ack-pending-note"
                >
                  标有 <span class="pending-tag">[待确认]</span> 的段落含未经原话核对的内容，请逐段对照出处后再确认入书。
                </p>
                <el-button
                  type="primary"
                  data-testid="confirm-draft"
                  :loading="confirmingDraft"
                  :disabled="!canConfirmDraft"
                  @click="confirmDraft"
                >
                确认这份草稿入书
                </el-button>
                <el-button
                  data-testid="share-draft"
                  :loading="sharing"
                  @click="createShareLink"
                >
                  生成只读分享链接
                </el-button>
                <div v-if="shareUrl" class="muted" data-testid="share-link-result" style="margin-top: 12px">
                  <p>只读分享链接（{{ shareExpiresAt }} 前有效，无需登录即可查看）：</p>
                  <a :href="shareUrl" target="_blank" rel="noopener">{{ shareUrl }}</a>
                  <div style="margin-top: 8px">
                    <el-button size="small" data-testid="revoke-share-link" @click="revokeShareLink">撤销这条分享链接</el-button>
                  </div>
                </div>
                <div v-if="shareLinks.length" data-testid="share-link-list" style="margin-top: 16px">
                  <p class="muted">本书的分享记录（链接明文仅在生成时显示一次）：</p>
                  <ul style="padding-left: 18px">
                    <li v-for="item in shareLinks" :key="item.id" style="margin: 6px 0">
                      《{{ item.draftTitle }}》· {{ shareStatus(item) }} · 有效期至 {{ formatTime(item.expiresAt) }}
                      <el-button v-if="shareStatus(item) === '有效'" size="small" link type="danger" @click="revokeShareById(item.id)">撤销</el-button>
                    </li>
                  </ul>
                </div>
              </div>
            </template>
          </article>
        </div>

        <EmptyState v-else title="还没有成稿。" hint="选一段讲述，生成第一版。之后每次修改都会留一个版本。" />
      </el-tab-pane>

      <el-tab-pane label="已确认入书" name="confirmed-draft">
        <div class="card final-panel" data-testid="confirmed-draft-panel">
          <template v-if="final?.confirmed && final.source === 'DRAFT'">
            <el-tag type="success" effect="light">已确认入书</el-tag>
            <h3>v{{ final.draftVersion }} · {{ confirmedDraftTitle }}</h3>
            <p class="muted">
              确认人 {{ final.confirmedBy || '—' }} · 确认时间 {{ formatTime(final.confirmedAt) }}
            </p>
            <p>做成书时，会按这份已确认的成稿排版；未确认的段落不会悄悄进入成书。</p>
          </template>
          <template v-else-if="final?.source === 'DRAFT'">
            <el-alert
              type="warning"
              :closable="false"
              show-icon
              title="已确认成稿不可用，请重新确认"
              data-testid="confirmed-draft-unavailable"
            />
            <p>此前确认的草稿已不存在或没有内容，预览会拒绝生成。请回「候选草稿」重新选择并确认，或改用讲述原话。</p>
            <p class="muted">
              上次确认人 {{ final.confirmedBy || '—' }} · 上次确认时间 {{ formatTime(final.confirmedAt) }}
            </p>
          </template>
          <template v-else>
            <p class="muted">尚未确认入书。</p>
            <p>在「候选草稿」里核对段落并确认后，这里会留下入书版本与确认信息。</p>
          </template>
        </div>
      </el-tab-pane>

      <el-tab-pane label="已确认使用原话" name="original">
        <div class="card final-panel" data-testid="original-final-panel">
          <template v-if="originalConfirmed && final">
            <el-tag type="success" effect="light" data-testid="original-confirmed-badge">当前已确认使用原话</el-tag>
            <p class="muted">
              确认人 {{ final.confirmedBy || '—' }} · 确认时间 {{ formatTime(final.confirmedAt) }}
            </p>
            <p>做成书时，会按讲述原话排版，不采用任何候选草稿。</p>
          </template>
          <template v-else>
            <span class="muted" data-testid="original-unconfirmed-badge">尚未确认</span>
            <p>这篇故事还没有确认入书的成稿。做成书时会暂按讲述原话排版；你也可以直接确认使用原话。</p>
            <el-button
              type="primary"
              data-testid="confirm-original"
              :loading="confirmingOriginal"
              :disabled="!storyId"
              @click="confirmOriginal"
            >
              确认使用讲述原话
            </el-button>
          </template>
          <div class="section-label">讲述原话</div>
          <blockquote class="original-story-text" data-testid="original-story-text">
            {{ selectedStory?.content || '正在读取原话…' }}
          </blockquote>
        </div>
      </el-tab-pane>
    </el-tabs>
  </section>
</template>
