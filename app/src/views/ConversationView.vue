<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api, streamConversation } from '../api/client'
import type { Conversation, Message } from '../api/types'

const route = useRoute()
const bookId = computed(() => route.params.bookId as string)

const conversation = ref<Conversation | null>(null)
const messages = ref<Message[]>([])
const draft = ref('')
const sending = ref(false)
const streaming = ref(false)
const error = ref('')
const scroller = ref<HTMLElement | null>(null)
let controller: AbortController | null = null

const conversationId = computed(() => conversation.value?.id ?? '')
const finished = computed(() => conversation.value?.state === 'finished')

async function open() {
  error.value = ''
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
  const placeholder: Message = { ...turn.reply, content: '' }
  messages.value.push(placeholder)
  await scrollToEnd()
  controller?.abort()
  controller = new AbortController()
  await streamReply(placeholder)
  if (!placeholder.content) placeholder.content = turn.reply.content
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

onMounted(async () => {
  try {
    await open()
    await scrollToEnd()
  } catch (e) {
    error.value = (e as Error).message
  }
})

onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <section>
    <h1>再说说</h1>
    <p class="muted">
      状态 {{ conversation?.state || '…' }} · 一次只问一个问题
      <el-button v-if="conversation" size="small" text data-testid="pause-conversation" @click="pause">
        先歇会儿
      </el-button>
    </p>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />

    <div ref="scroller" class="card" style="max-height: 52vh; overflow: auto" data-testid="message-list">
      <p v-if="messages.length === 0" class="muted">还没有聊过。写一句想说的，AI 会接着问。</p>
      <div
        v-for="message in messages"
        :key="message.id"
        :data-testid="message.role === 'user' ? 'message-user' : 'message-assistant'"
        style="margin: 10px 0"
      >
        <div class="muted">{{ message.role === 'user' ? '你' : '回声册' }}</div>
        <p style="margin: 2px 0">{{ message.content || '…' }}</p>
      </div>
    </div>

    <div class="card">
      <el-input
        v-model="draft"
        data-testid="chat-input"
        type="textarea"
        :rows="2"
        maxlength="2000"
        placeholder="接着讲，或回答刚才的问题"
        :disabled="finished"
        @keyup.ctrl.enter="send"
      />
      <div class="row" style="margin-top: 8px">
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
      <p v-if="finished" class="muted">这一段先聊到这儿。换一段讲述，可以接着问。</p>
    </div>
  </section>
</template>
