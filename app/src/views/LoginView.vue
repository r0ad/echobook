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
    <section class="auth-card">
      <header class="auth-brand">
        <span class="auth-mark">回</span>
        <div>
          <h1>回声册</h1>
          <p>他讲的每一句，都留在书里</p>
        </div>
      </header>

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
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 24px;
  background:
    radial-gradient(1200px 600px at 20% 0%, rgba(219, 180, 120, 0.18), transparent 60%),
    radial-gradient(900px 500px at 100% 100%, rgba(90, 120, 110, 0.14), transparent 60%),
    var(--eb-bg, #f7f4ef);
}
.auth-card {
  width: min(440px, 100%);
  background: #fffdf9;
  border: 1px solid #e8e0d4;
  border-radius: 20px;
  padding: 32px;
  box-shadow: 0 24px 60px rgba(60, 48, 32, 0.12);
}
.auth-brand {
  display: flex;
  gap: 14px;
  align-items: center;
  margin-bottom: 22px;
}
.auth-mark {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  background: #2f3a36;
  color: #f6f1e7;
  font-size: 20px;
  font-weight: 600;
}
.auth-brand h1 {
  margin: 0;
  font-size: 22px;
  letter-spacing: 0.04em;
}
.auth-brand p {
  margin: 4px 0 0;
  color: #7a7268;
  font-size: 13px;
}
.auth-tabs {
  display: flex;
  gap: 8px;
  background: #f1ece3;
  padding: 4px;
  border-radius: 12px;
  margin-bottom: 20px;
}
.auth-tabs button {
  flex: 1;
  border: 0;
  background: transparent;
  padding: 9px 0;
  border-radius: 9px;
  color: #7a7268;
  cursor: pointer;
  font-size: 14px;
}
.auth-tabs button.active {
  background: #fffdf9;
  color: #2f3a36;
  font-weight: 600;
  box-shadow: 0 2px 6px rgba(60, 48, 32, 0.08);
}
.auth-submit {
  width: 100%;
  margin-top: 6px;
}
.auth-demo {
  margin: 18px 0 0;
  font-size: 13px;
  color: #7a7268;
}
.auth-note {
  margin: 10px 0 0;
  font-size: 12px;
  color: #9a9187;
}
</style>
