<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api, ApiError } from '../api/client'
import type { Outline, Story } from '../api/types'
import { themeLabel } from '../lib/themes'
import {
  createOutlineDraft,
  moveChapter,
  moveStory,
  moveStoryBy,
  storyExcerpt,
  validateDraft,
} from '../lib/outlineDraft'
import type { OutlineDraftChapter } from '../lib/outlineDraft'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'

interface DragPayload {
  chapterIndex: number
  storyIndex: number
  storyId: string
}

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const outline = ref<Outline | null>(null)
const stories = ref<Story[]>([])
const generating = ref(false)
const error = ref('')
const loading = ref(false)
const editing = ref(false)
const saving = ref(false)
const draftChapters = ref<OutlineDraftChapter[]>([])
const editBaseVersion = ref<number | null>(null)
const conflict = ref(false)
const dragPayload = ref<DragPayload | null>(null)
const dragOver = ref('')

const storyById = computed(() => new Map(stories.value.map((story) => [story.id, story])))

function storyText(storyId: string) {
  return storyExcerpt(storyById.value.get(storyId)?.content ?? '')
}

function startEdit() {
  if (!outline.value) return
  draftChapters.value = createOutlineDraft(outline.value)
  editBaseVersion.value = outline.value.version
  conflict.value = false
  editing.value = true
  error.value = ''
}

function cancelEdit() {
  editing.value = false
  conflict.value = false
  error.value = ''
  dragPayload.value = null
  dragOver.value = ''
  draftChapters.value = []
}

function moveChapterDraft(index: number, delta: number) {
  draftChapters.value = moveChapter(draftChapters.value, index, delta)
}

function moveStoryDraft(chapterIndex: number, storyIndex: number, delta: number) {
  draftChapters.value = moveStoryBy(draftChapters.value, chapterIndex, storyIndex, delta)
}

function moveStoryToChapter(chapterIndex: number, storyIndex: number, target: string | number) {
  const targetIndex = Number(target)
  const targetChapter = draftChapters.value[targetIndex]
  if (!targetChapter || targetIndex === chapterIndex) return
  draftChapters.value = moveStory(
    draftChapters.value,
    chapterIndex,
    storyIndex,
    targetIndex,
    targetChapter.storyIds.length,
  )
}

function onDragStart(chapterIndex: number, storyIndex: number, event: DragEvent) {
  const storyId = draftChapters.value[chapterIndex]?.storyIds[storyIndex]
  if (!storyId) return
  dragPayload.value = { chapterIndex, storyIndex, storyId }
  dragOver.value = ''
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
    event.dataTransfer.setData('text/plain', storyId)
  }
}

function onDragEnd() {
  dragPayload.value = null
  dragOver.value = ''
}

function applyDrop(targetChapter: number, insertIndex: number) {
  const payload = dragPayload.value
  if (!payload) return
  draftChapters.value = moveStory(
    draftChapters.value,
    payload.chapterIndex,
    payload.storyIndex,
    targetChapter,
    insertIndex,
  )
  dragPayload.value = null
  dragOver.value = ''
}

/** 悬停在某篇上时插到它前面；同章向下拖要扣掉被拿走的自己。 */
function dropBefore(chapterIndex: number, storyIndex: number) {
  const payload = dragPayload.value
  if (!payload) return
  const insertIndex =
    payload.chapterIndex === chapterIndex && payload.storyIndex < storyIndex ? storyIndex - 1 : storyIndex
  applyDrop(chapterIndex, insertIndex)
}

/** 放到章末尾；同章时也是「拿出自己以后」的末尾。 */
function dropTail(chapterIndex: number) {
  const payload = dragPayload.value
  if (!payload) return
  const length = draftChapters.value[chapterIndex]?.storyIds.length ?? 0
  applyDrop(chapterIndex, payload.chapterIndex === chapterIndex ? length - 1 : length)
}

function storyDropKey(chapterIndex: number, storyIndex: number) {
  return `story-${chapterIndex}-${storyIndex}`
}

function tailDropKey(chapterIndex: number) {
  return `tail-${chapterIndex}`
}

async function saveEdit() {
  const invalid = validateDraft(draftChapters.value)
  if (invalid) {
    error.value = `第 ${invalid.index + 1} 章：${invalid.message}`
    return
  }
  saving.value = true
  error.value = ''
  try {
    outline.value = await api.reviseOutline(
      bookId.value,
      draftChapters.value.map((chapter) => ({
        theme: chapter.theme,
        title: chapter.title.trim(),
        storyIds: [...chapter.storyIds],
      })),
      editBaseVersion.value ?? undefined,
    )
    editing.value = false
    conflict.value = false
    dragPayload.value = null
    dragOver.value = ''
    draftChapters.value = []
  } catch (e) {
    if (e instanceof ApiError && e.code === 'EB-40905') {
      conflict.value = true
    }
    error.value = (e as Error).message
  } finally {
    saving.value = false
  }
}

async function load() {
  loading.value = true
  let loadedOutline: Outline | null = null
  try {
    loadedOutline = await api.getOutline(bookId.value)
  } catch {
    // 还没生成过目录时，仍然要载入讲述摘录，供首次生成的编辑使用。
  }
  stories.value = await api.listStories(bookId.value).catch(() => [] as Story[])
  outline.value = loadedOutline
  loading.value = false
}

async function reloadLatest() {
  cancelEdit()
  await load()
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
    <PageHeader
      eyebrow="目录"
      title="十二个主题，把这辈子慢慢归位。"
      description="先把讲述分进章，再补空着的主题。缺口不是缺点，是下一次想问的话。"
    >
      <template #actions>
        <el-button v-if="!editing" type="primary" data-testid="generate-outline" :loading="generating" @click="generate">生成目录</el-button>
        <el-button v-if="outline && !editing" data-testid="edit-outline" @click="startEdit">编辑目录</el-button>
        <el-button v-if="outline && !editing" @click="$router.push(`/books/${bookId}/preview`)">做成书看看</el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error && !editing" class="error" type="error" :title="error" show-icon />

    <div v-if="outline" class="row" style="margin-bottom: 16px">
      <span class="muted">v{{ outline.version }} · {{ outline.totalStories }} 段 · {{ outline.chapters.length }} 章</span>
      <span class="spacer"></span>
      <span class="muted">共 {{ outline.gaps.length }} 个缺口主题</span>
    </div>

    <div v-if="loading" class="muted">正在翻目录…</div>
    <EmptyState
      v-else-if="!outline && !editing"
      title="还没有目录。"
      hint="点「生成目录」，把散落的讲述归成章。之后可以再生成新版本。"
    />

    <div v-if="editing" class="outline-editor" data-testid="outline-editor">
      <div class="outline-editor-head">
        <div>
          <strong>编排这一版目录</strong>
          <p>拖动讲述到章节末尾或其他讲述前；也可以用前移、后移和目标章下拉精调。保存会新增版本，旧版保留。</p>
        </div>
        <span class="outline-base-version">基于 v{{ editBaseVersion }}</span>
      </div>

      <el-alert v-if="error" class="error" type="error" :title="error" :closable="false" show-icon>
        <template v-if="conflict">
          <p>草稿还在原处，没有覆盖更新的目录。可以先复制需要的内容，再放弃草稿载入最新版。</p>
          <el-button size="small" data-testid="reload-outline" @click="reloadLatest">放弃草稿并载入最新版</el-button>
        </template>
      </el-alert>

      <div
        v-for="(chapter, chapterIndex) in draftChapters"
        :key="chapter.theme"
        class="outline-draft-chapter"
        :data-testid="`draft-chapter-${chapter.theme}`"
      >
        <div class="outline-chapter-head">
          <span class="chapter-no">{{ chapterIndex + 1 }}</span>
          <div class="outline-chapter-identity">
            <strong>{{ themeLabel(chapter.theme) }}</strong>
            <span class="muted">{{ chapter.storyIds.length }} 篇</span>
          </div>
          <div class="outline-chapter-actions">
            <el-button
              size="small"
              :disabled="chapterIndex === 0"
              :data-testid="`chapter-up-${chapter.theme}`"
              :aria-label="`上移${themeLabel(chapter.theme)}章`"
              @click="moveChapterDraft(chapterIndex, -1)"
            >上移</el-button>
            <el-button
              size="small"
              :disabled="chapterIndex === draftChapters.length - 1"
              :data-testid="`chapter-down-${chapter.theme}`"
              :aria-label="`下移${themeLabel(chapter.theme)}章`"
              @click="moveChapterDraft(chapterIndex, 1)"
            >下移</el-button>
          </div>
        </div>

        <el-input
          v-model="chapter.title"
          class="outline-title-input"
          maxlength="60"
          show-word-limit
          :aria-label="`${themeLabel(chapter.theme)}标题`"
        />

        <ul v-if="chapter.storyIds.length" class="outline-story-list">
          <li
            v-for="(storyId, storyIndex) in chapter.storyIds"
            :key="storyId"
            class="outline-story-item"
            :class="{
              'is-dragging': dragPayload?.storyId === storyId,
              'is-drop-before': dragOver === storyDropKey(chapterIndex, storyIndex),
            }"
            draggable="true"
            :data-testid="`story-item-${storyId}`"
            @dragstart="onDragStart(chapterIndex, storyIndex, $event)"
            @dragend="onDragEnd"
            @dragover.prevent="dragOver = storyDropKey(chapterIndex, storyIndex)"
            @dragleave.self="dragOver = ''"
            @drop.prevent="dropBefore(chapterIndex, storyIndex)"
          >
            <span class="outline-drag-handle" aria-hidden="true">⋮⋮</span>
            <span class="outline-story-excerpt" :title="storyText(storyId)">{{ storyText(storyId) }}</span>
            <div class="outline-story-actions">
              <el-button
                text
                size="small"
                :disabled="storyIndex === 0"
                :data-testid="`story-up-${storyId}`"
                :aria-label="`前移讲述：${storyText(storyId)}`"
                @click="moveStoryDraft(chapterIndex, storyIndex, -1)"
              >前移</el-button>
              <el-button
                text
                size="small"
                :disabled="storyIndex === chapter.storyIds.length - 1"
                :data-testid="`story-down-${storyId}`"
                :aria-label="`后移讲述：${storyText(storyId)}`"
                @click="moveStoryDraft(chapterIndex, storyIndex, 1)"
              >后移</el-button>
              <el-select
                class="outline-story-target"
                size="small"
                :model-value="''"
                placeholder="移到…"
                :aria-label="`把讲述移到其他章：${storyText(storyId)}`"
                :data-testid="`story-target-${storyId}`"
                @change="(target: string | number) => moveStoryToChapter(chapterIndex, storyIndex, target)"
              >
                <el-option
                  v-for="(target, targetIndex) in draftChapters"
                  v-show="targetIndex !== chapterIndex"
                  :key="target.theme"
                  :label="themeLabel(target.theme)"
                  :value="targetIndex"
                />
              </el-select>
            </div>
          </li>
        </ul>
        <p v-else class="outline-empty-chapter">这一章暂时没有讲述，仍可以从其他章拖进来。</p>

        <div
          class="outline-drop-tail"
          :class="{ 'is-drop-target': dragOver === tailDropKey(chapterIndex) }"
          :data-testid="`drop-tail-${chapter.theme}`"
          @dragover.prevent="dragOver = tailDropKey(chapterIndex)"
          @dragleave.self="dragOver = ''"
          @drop.prevent="dropTail(chapterIndex)"
        >拖到这里：放到「{{ themeLabel(chapter.theme) }}」末尾</div>
      </div>

      <div class="outline-editor-footer">
        <el-button type="primary" data-testid="save-outline" :loading="saving" :disabled="conflict" @click="saveEdit">保存为新版本</el-button>
        <el-button data-testid="cancel-outline" :disabled="saving" @click="cancelEdit">取消</el-button>
        <span v-if="conflict" class="muted">当前草稿基于旧版本，请先载入最新版再继续编辑。</span>
      </div>
    </div>

    <template v-else-if="outline">
      <div class="chapter-grid">
        <article v-for="(chapter, index) in outline.chapters" :key="chapter.theme" class="chapter-card" data-testid="chapter-item">
          <span class="chapter-no">{{ index + 1 }}</span>
          <h3>{{ themeLabel(chapter.theme) }}</h3>
          <p class="chapter-meta">{{ chapter.title }} · {{ chapter.count }} 篇</p>
        </article>
      </div>

      <div class="gap-block">
        <div class="row">
          <h2 style="font-size: 17px">缺口 <span data-testid="gap-count">{{ outline.gaps.length }}</span> 个</h2>
        </div>
        <div class="gap-list">
          <span v-for="gap in outline.gaps" :key="gap" class="gap-tag">{{ themeLabel(gap) }}</span>
          <span v-if="outline.gaps.length === 0" class="muted">主题都齐了。</span>
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.outline-editor {
  display: flex;
  flex-direction: column;
  gap: var(--eb-space-4);
}

.outline-editor-head,
.outline-chapter-head,
.outline-editor-footer {
  display: flex;
  align-items: center;
  gap: var(--eb-space-3);
  flex-wrap: wrap;
}

.outline-editor-head {
  align-items: flex-start;
  justify-content: space-between;
}

.outline-editor-head p {
  margin-top: 4px;
  color: var(--eb-muted);
  font-size: 13px;
  line-height: 1.7;
}

.outline-base-version {
  flex-shrink: 0;
  padding: 4px 10px;
  border: 1px solid var(--eb-line);
  border-radius: var(--eb-radius-pill);
  background: var(--eb-surface);
  color: var(--eb-muted);
  font-size: 12px;
}

.outline-draft-chapter {
  padding: var(--eb-space-4);
  border: 1px solid var(--eb-line);
  border-radius: var(--eb-radius);
  background: var(--eb-surface);
}

.outline-chapter-head {
  margin-bottom: 10px;
}

.outline-chapter-head .chapter-no {
  margin-bottom: 0;
  flex-shrink: 0;
}

.outline-chapter-identity {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex: 1;
  min-width: 100px;
}

.outline-chapter-actions {
  display: flex;
  gap: 6px;
}

.outline-title-input {
  margin-bottom: 10px;
}

.outline-story-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.outline-story-item {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 44px;
  padding: 6px 8px;
  border: 1px solid var(--eb-line);
  border-radius: var(--eb-radius-sm);
  background: var(--eb-surface-muted);
  cursor: grab;
  transition: border-color 0.15s ease, opacity 0.15s ease, background 0.15s ease;
}

.outline-story-item.is-dragging {
  opacity: 0.45;
}

.outline-story-item.is-drop-before,
.outline-drop-tail.is-drop-target {
  border-color: var(--eb-primary);
  background: var(--eb-primary-soft);
  box-shadow: 0 0 0 2px var(--eb-primary-soft);
}

.outline-drag-handle {
  flex-shrink: 0;
  color: var(--eb-muted);
  font-size: 13px;
  letter-spacing: -2px;
  user-select: none;
}

.outline-story-excerpt {
  flex: 1;
  min-width: 0;
  color: var(--eb-ink-soft);
  font-family: var(--eb-font-display);
  font-size: 14px;
  line-height: 1.6;
  overflow-wrap: anywhere;
}

.outline-story-actions {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
  cursor: default;
}

.outline-story-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.outline-story-target {
  width: 92px;
  margin-left: 4px;
}

.outline-empty-chapter {
  margin: 4px 0 8px;
  color: var(--eb-muted);
  font-size: 13px;
}

.outline-drop-tail {
  margin-top: 8px;
  padding: 9px 12px;
  border: 1px dashed var(--eb-line-strong);
  border-radius: var(--eb-radius-sm);
  color: var(--eb-muted);
  font-size: 12px;
  text-align: center;
  transition: border-color 0.15s ease, background 0.15s ease;
}

.outline-editor-footer {
  padding-top: 4px;
}

@media (max-width: 640px) {
  .outline-story-item {
    flex-wrap: wrap;
  }

  .outline-story-excerpt {
    flex-basis: calc(100% - 32px);
  }

  .outline-story-actions {
    width: 100%;
    padding-left: 22px;
    flex-wrap: wrap;
  }
}
</style>
