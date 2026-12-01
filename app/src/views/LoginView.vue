<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const mode = ref<'login' | 'register'>('login')
const form = reactive({ email: '', password: '', displayName: '' })
const submitting = ref(false)
const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const isDev = import.meta.env.DEV

async function submit() {
  if (submitting.value) return
  submitting.value = true
  try {
    if (mode.value === 'login') {
      await auth.login(form.email.trim(), form.password)
    } else {
      await auth.register(form.email.trim(), form.password, form.displayName.trim())
    }
    const next = typeof route.query.next === 'string' ? route.query.next : '/'
    await router.replace(next)
  } catch (err) {
    ElMessage.error((err as Error).message || '操作失败，请稍后再试')
  } finally {
    submitting.value = false
  }
}

function useDemo() {
  form.email = 'demo@echobook.local'
  form.password = 'demo1234'
  mode.value = 'login'
}
</script>

<template>
  <div class="auth-page">
    <h1 class="visually-hidden">回声册</h1>
    <aside class="auth-art">
      <div class="art-brand">
        <span class="brand-mark">回</span>
        <div class="brand-text">
          <strong>回声册</strong>
          <small>EchoBook</small>
        </div>
      </div>

      <div>
        <p class="art-title">他讲的每一句，<br />都留在书里。</p>
        <p class="art-sub">每周一个提问，讲一段就好。照片、原话和成稿都留在同一个地方，最后印成一本可以翻开的书。</p>
      </div>

      <p class="art-quote">「写下来的，是记忆；<br />说出来的，才是那个人。」</p>
    </aside>

    <main class="auth-panel">
      <section class="auth-card">
        <h1>{{ mode === 'login' ? '回来继续写' : '从一个名字开始' }}</h1>
        <p class="auth-sub">{{ mode === 'login' ? '登录后，回到自己的书架。' : '注册后，先替家人建一本书。' }}</p>

        <div class="auth-tabs">
          <button :class="{ active: mode === 'login' }" @click="mode = 'login'">登录</button>
          <button :class="{ active: mode === 'register' }" @click="mode = 'register'">注册</button>
        </div>

        <el-form label-position="top" @submit.prevent="submit">
          <el-form-item v-if="mode === 'register'" label="怎么称呼你">
            <el-input v-model="form.displayName" placeholder="例如：小林" size="large" />
          </el-form-item>
          <el-form-item label="邮箱">
            <el-input v-model="form.email" type="email" placeholder="you@example.com" size="large" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input
              v-model="form.password"
              type="password"
              show-password
              placeholder="至少 8 位"
              size="large"
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-button class="auth-submit" type="primary" size="large" :loading="submitting" @click="submit">
            {{ mode === 'login' ? '登录' : '注册并开始' }}
          </el-button>
        </el-form>

        <p v-if="isDev" class="auth-demo">
          演示账号：demo@echobook.local / demo1234
          <el-button link type="primary" @click="useDemo">填入</el-button>
        </p>
        <p class="auth-note">你写下和说下的内容，只对这本书的家人可见。</p>
      </section>
    </main>
  </div>
</template>
