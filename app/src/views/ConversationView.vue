<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api, streamConversation } from '../api/client'
import type { Conversation, Message } from '../api/types'
import PageHeader from '../components/PageHeader.vue'
import { conversationImportPreview } from '../lib/conversationBook'
import { conversationReplyPresentation } from '../lib/conversationReply'

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const conversation = ref<Conversation | null>(null)
const ai = ref<{ mode: 'llm' | 'stub'; model: string } | null>(null)
const messages = ref<Message[]>([])
const draft = ref('')
const sending = ref(false)
const streaming = ref(false)
const importing = ref(false)
const importNotice = ref('')
const error = ref('')
const scroller = ref<HTMLElement | null>(null)
let controller: AbortController | null = null

const conversationId = computed(() => conversation.value?.id ?? '')
const finished = computed(() => conversation.value?.state === 'finished')
const importPreview = computed(() => conversationImportPreview(messages.value))
const canImport = computed(
  () =>
    Boolean(conversationId.value) &&
    importPreview.value.ready &&
    !sending.value &&
    !streaming.value &&
    !importing.value,
)
const importHint = computed(() => {
  if (!importPreview.value.wordCount) return '聊完后，可以把你说过的原话收进书里。'
  if (!importPreview.value.ready) {
    return `已讲 ${importPreview.value.wordCount} 字，再讲几句就能收进书中（至少 20 字）。`
  }
  return `将收进 ${importPreview.value.wordCount} 字你的原话；只收“你”说的话，保存为草稿后可继续修改。`
})

async function open() {
  error.value = ''
  importNotice.value = ''
  const key = `echobook.conversation.${bookId.value}`
  const existing = sessionStorage.getItem(key)
  if (existing) {
    try {
      const detail = await api.getConversation(existing)
      conversation.value = detail.conversation
      messages.value = detail.messages
      return
    } catch {
      sessionStorage.removeItem(key)
    }
  }
  const created = await api.createConversation(bookId.value)
  conversation.value = created
  sessionStorage.setItem(key, created.id)
  messages.value = []
}

async function scrollToEnd() {
  await nextTick()
  scroller.value?.scrollTo({ top: scroller.value.scrollHeight })
}

async function streamReply(target: Message) {
  streaming.value = true
  let received = ''
  try {
    await streamConversation(
      conversationId.value,
      {
        onState: (state) => {
          if (conversation.value) conversation.value.state = state
        },
        onDelta: (text) => {
          received += text
          target.content = received
          void scrollToEnd()
        },
        onDone: (messageId) => {
          target.id = messageId || target.id
        },
      },
      controller?.signal,
    )
  } catch (e) {
    if ((e as Error).name !== 'AbortError') error.value = (e as Error).message
  } finally {
    streaming.value = false
    void scrollToEnd()
  }
}

async function send() {
  const text = draft.value.trim()
  if (!text || sending.value || finished.value || !conversationId.value) return
  sending.value = true
  error.value = ''
  importNotice.value = ''
  draft.value = ''
  const turn = await api
    .postMessage(conversationId.value, text)
    .catch((e: Error) => {
      error.value = e.message
      return null
    })
  if (!turn) {
    sending.value = false
    return
  }
  conversation.value = turn.conversation
  messages.value.push(turn.userMessage)
  const replyPresentation = conversationReplyPresentation(turn.reply)
  const reply = reactive<Message>({ ...turn.reply, content: replyPresentation.content })
  messages.value.push(reply)
  await scrollToEnd()
  if (replyPresentation.stream) {
    controller?.abort()
    controller = new AbortController()
    await streamReply(reply)
    if (!reply.content) reply.content = turn.reply.content
  }
  sending.value = false
}

async function pause() {
  if (!conversationId.value) return
  try {
    conversation.value = await api.pauseConversation(conversationId.value)
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function importToBook() {
  if (!canImport.value) return
  importing.value = true
  error.value = ''
  importNotice.value = ''
  const wordCount = importPreview.value.wordCount
  try {
    const saved = await api.importConversationToBook(conversationId.value)
    importNotice.value = `已把 ${wordCount} 字收进书中，保存为 ${saved.length} 段草稿。`
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    importing.value = false
  }
}

async function startNew() {
  if (!bookId.value) return
  controller?.abort()
  error.value = ''
  importNotice.value = ''
  try {
    sessionStorage.removeItem(`echobook.conversation.${bookId.value}`)
    const created = await api.createConversation(bookId.value)
    conversation.value = created
    sessionStorage.setItem(`echobook.conversation.${bookId.value}`, created.id)
    messages.value = []
  } catch (e) {
    error.value = (e as Error).message
  }
}

const stateLabel = computed(() => {
  switch (conversation.value?.state) {
    case 'finished':
      return '这段聊完了'
    case 'paused':
      return '先歇会儿，随时能接着讲'
    default:
      return '一次只问一个问题'
  }
})

onMounted(async () => {
  try {
    await open()
    await scrollToEnd()
  } catch (e) {
    error.value = (e as Error).message
  }
  try {
    ai.value = (await api.meta()).ai ?? null
  } catch {
    ai.value = null
  }
})

onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <section>
    <PageHeader eyebrow="再说说" title="把刚才那段，聊得再细一点。" :description="stateLabel">
      <template #actions>
        <el-tooltip
          v-if="ai"
          content="接入模型后由 DeepSeek 生成追问与成稿；未配置时使用本地模板，内容仍可编辑。"
          placement="bottom"
        >
          <el-tag class="ai-status" size="small" :type="ai.mode === 'llm' ? 'success' : 'info'" effect="plain">
            {{ ai.mode === 'llm' ? `AI 已接入 · ${ai.model}` : 'AI 未配置 · 本地回复' }}
          </el-tag>
        </el-tooltip>
        <el-button v-if="conversation" data-testid="pause-conversation" @click="pause">先歇会儿</el-button>
        <el-button
          v-if="conversation && (finished || conversation.state === 'paused')"
          data-testid="start-new-conversation"
          @click="startNew"
        >
          再开一段
        </el-button>
        <el-button @click="$router.push(`/books/${bookId}/draft`)">去成稿</el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />
    <el-alert
      v-if="conversation?.summary"
      class="session-summary"
      data-testid="session-summary"
      type="info"
      :closable="false"
      title="这段聊到的（取自你的原话，下次新开一段时会接着参考）"
      :description="conversation.summary"
      show-icon
    />
    <el-alert
      v-if="importNotice"
      class="import-success"
      data-testid="conversation-import-success"
      type="success"
      :closable="false"
      show-icon
    >
      <template #title>
        <span>{{ importNotice }}</span>
        <el-button link type="primary" @click="$router.push(`/books/${bookId}/draft`)">
          去成稿看看
        </el-button>
      </template>
    </el-alert>

    <div class="import-panel" data-testid="conversation-import-panel">
      <div class="import-copy">
        <strong>把这段收进书里</strong>
        <span data-testid="conversation-import-hint">{{ importHint }}</span>
      </div>
      <el-button
        type="primary"
        plain
        data-testid="import-conversation"
        :loading="importing"
        :disabled="!canImport"
        @click="importToBook"
      >
        收进书中
      </el-button>
    </div>

    <div class="chat-shell">
      <div ref="scroller" class="chat-window" data-testid="message-list">
        <div v-if="messages.length === 0" class="empty" style="border: 0; background: transparent">
          <p class="empty-title">还没有聊过。</p>
          <p class="empty-hint">写一句想说的，回声册会接着问。答不上来也没关系，可以跳过。</p>
        </div>

        <div
          v-for="message in messages"
          :key="message.id"
          :class="['bubble', message.role === 'user' ? 'user' : 'assistant']"
          :data-testid="message.role === 'user' ? 'message-user' : 'message-assistant'"
        >
          <span class="bubble-who">{{ message.role === 'user' ? '你' : '回声册' }}</span>
          <div class="bubble-body">{{ message.content || '…' }}</div>
        </div>
      </div>

      <div class="composer">
        <el-input
          v-model="draft"
          data-testid="chat-input"
          type="textarea"
          :rows="3"
          maxlength="2000"
          resize="vertical"
          placeholder="接着讲，或回答刚才的问题"
          :disabled="finished"
          @keyup.ctrl.enter="send"
        />
        <div class="row">
          <span class="muted">Ctrl+Enter 发送 · {{ sending || streaming ? '正在回…' : '可以写' }}</span>
          <span class="spacer"></span>
          <el-button
            type="primary"
            data-testid="send-message"
            :disabled="!draft.trim() || sending || streaming || finished"
            @click="send"
          >
            发出去
          </el-button>
        </div>
      </div>
    </div>
  </section>
</template>
