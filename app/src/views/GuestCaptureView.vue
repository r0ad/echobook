<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api/client'
import type { PublicCaptureInvite } from '../api/types'
import { guestCanSubmit, guestCharacterCount, guestLengthHint } from '../lib/guestCapture'

const route = useRoute()
const token = computed(() => String(route.params.token || ''))
const invite = ref<PublicCaptureInvite | null>(null)
const loading = ref(true)
const unavailable = ref(false)
const error = ref('')
const content = ref('')
const submitting = ref(false)
const delivered = ref(false)
const deliveredCount = ref(0)

const count = computed(() => guestCharacterCount(content.value))
const hint = computed(() => guestLengthHint(content.value))
const canSubmit = computed(() => guestCanSubmit(content.value, submitting.value))

async function open() {
  loading.value = true
  unavailable.value = false
  error.value = ''
  invite.value = null
  try {
    invite.value = await api.getCaptureInvite(token.value)
  } catch {
    unavailable.value = true
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (!canSubmit.value) return
  submitting.value = true
  error.value = ''
  delivered.value = false
  try {
    const receipt = await api.submitGuestStory(token.value, content.value.trim())
    deliveredCount.value = receipt.wordCount
    delivered.value = true
    content.value = ''
  } catch (e) {
    const failure = e as { status?: number; message?: string }
    if (failure.status === 404) unavailable.value = true
    else error.value = '暂时没有交上，内容还在这里。请检查网络后再试一次。'
  } finally {
    submitting.value = false
  }
}

watch(content, (next) => {
  // 提交成功后会清空输入框；只有长辈再次动笔才开始下一段，不能误藏刚出现的回执。
  if (delivered.value && next.trim().length > 0) delivered.value = false
})
onMounted(open)
</script>

<template>
  <main class="guest-page">
    <header class="guest-brand">
      <span class="brand-mark">回</span>
      <div><strong>回声册</strong><small>把往事写下来，留给家人</small></div>
    </header>

    <div v-if="loading" class="guest-card muted" role="status">正在打开讲述邀请…</div>
    <section v-else-if="unavailable" class="guest-card" data-testid="invite-unavailable">
      <h1>这份邀请暂时打不开了</h1>
      <p>讲述邀请不存在或已失效，请让家人重新分享一个链接。</p>
    </section>
    <section v-else-if="invite" class="guest-card">
      <p class="guest-kicker">想请你讲一段</p>
      <h1 data-testid="invite-book-title">{{ invite.bookTitle }}</h1>
      <p class="guest-lead">不用注册，也不用登录。想到哪儿就写到哪儿，写好后会收进这本书里。</p>

      <div v-if="delivered" class="guest-delivered" role="status" data-testid="guest-delivered">
        <strong>已经收到了</strong>
        <span>这 {{ deliveredCount }} 个字已经交到家人手里。想再讲一段，可以接着写。</span>
      </div>
      <p v-if="error" class="guest-error" role="alert">{{ error }}</p>

      <label for="guest-story">想讲的那件事</label>
      <textarea
        id="guest-story"
        v-model="content"
        data-testid="guest-story-input"
        rows="10"
        maxlength="5000"
        placeholder="比如：年轻时第一次离家的那趟火车，窗外的田野和心里的舍不得……"
      ></textarea>
      <div class="guest-meta">
        <span>{{ count }} 字</span>
        <span data-testid="guest-length-hint">{{ hint }}</span>
      </div>
      <button
        type="button"
        class="guest-submit"
        data-testid="guest-submit"
        :disabled="!canSubmit"
        @click="submit"
      >
        {{ submitting ? '正在交…' : '写好了，交给家人' }}
      </button>
      <p class="guest-note">这段文字只有这本书的家人能看到。</p>
    </section>
  </main>
</template>

<style scoped>
.guest-page { min-height: 100vh; box-sizing: border-box; padding: 28px 18px 56px; background: #f5efe3; color: #302b26; display: flex; flex-direction: column; align-items: center; gap: 24px; font-family: inherit; }
.guest-brand { display: flex; align-items: center; gap: 12px; }
.guest-brand strong { display: block; font-size: 22px; letter-spacing: .08em; }
.guest-brand small { display: block; margin-top: 3px; color: #75695d; font-size: 13px; }
.guest-brand .brand-mark { display: inline-flex; width: 46px; height: 46px; align-items: center; justify-content: center; border-radius: 14px; background: #8b3a2b; color: #fff8ed; font-size: 24px; }
.guest-card { width: min(100%, 680px); box-sizing: border-box; padding: clamp(24px, 6vw, 48px); border: 1px solid #e5d9c6; border-radius: 24px; background: #fffdf8; box-shadow: 0 18px 45px rgba(63, 44, 28, .08); }
.guest-card h1 { margin: 6px 0 14px; font-size: clamp(30px, 6vw, 44px); line-height: 1.28; }
.guest-card p { font-size: 19px; line-height: 1.8; }
.guest-kicker { margin: 0; color: #8b3a2b; font-weight: 700; letter-spacing: .08em; }
.guest-lead { color: #6b5e52; }
.guest-card label { display: block; margin: 26px 0 10px; font-size: 21px; font-weight: 700; }
.guest-card textarea { width: 100%; box-sizing: border-box; padding: 18px; border: 2px solid #d8cbb8; border-radius: 16px; background: #fffefb; color: #302b26; font: inherit; font-size: 23px; line-height: 1.85; resize: vertical; }
.guest-card textarea:focus { outline: 3px solid rgba(139, 58, 43, .22); border-color: #8b3a2b; }
.guest-meta { display: flex; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin: 10px 2px 22px; color: #75695d; font-size: 17px; }
.guest-submit { width: 100%; min-height: 62px; border: 0; border-radius: 16px; background: #8b3a2b; color: #fffaf1; font: inherit; font-size: 22px; font-weight: 700; cursor: pointer; }
.guest-submit:disabled { opacity: .42; cursor: not-allowed; }
.guest-submit:focus-visible { outline: 3px solid #302b26; outline-offset: 3px; }
.guest-note { margin: 16px 0 0; text-align: center; color: #75695d; font-size: 15px !important; }
.guest-delivered { display: flex; flex-direction: column; gap: 4px; margin: 20px 0 4px; padding: 16px 18px; border-radius: 14px; background: #eaf3e8; color: #285236; }
.guest-delivered strong { font-size: 20px; }
.guest-delivered span { font-size: 17px; line-height: 1.65; }
.guest-error { padding: 12px 16px; border-radius: 12px; background: #fbeae4; color: #8b3a2b; font-size: 17px !important; }
@media (max-width: 480px) { .guest-page { padding: 20px 12px 40px; } .guest-card { border-radius: 18px; } .guest-card p { font-size: 18px; } }
</style>
