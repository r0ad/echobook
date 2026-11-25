<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api/client'
import type { Book } from '../api/types'

const router = useRouter()
const books = ref<Book[]>([])
const loading = ref(false)
const creating = ref(false)
const title = ref('')
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    books.value = await api.listBooks()
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

async function create() {
  if (!title.value.trim() || creating.value) return
  creating.value = true
  error.value = ''
  try {
    const book = await api.createBook(title.value.trim())
    books.value = [book, ...books.value]
    title.value = ''
    router.push(`/books/${book.id}`)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    creating.value = false
  }
}

onMounted(load)
</script>

<template>
  <section>
    <h1>书架</h1>
    <p class="muted">一个人的一生，从一段话开始。</p>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon>
      <template #default>
        <el-button size="small" @click="load">重试</el-button>
      </template>
    </el-alert>

    <div class="card">
      <div class="row">
        <el-input
          v-model="title"
          data-testid="new-book-title"
          placeholder="给这本书起个名字，比如「我的一生」"
          maxlength="80"
          style="flex: 1; min-width: 220px"
          @keyup.enter="create"
        />
        <el-button
          type="primary"
          data-testid="create-book"
          :loading="creating"
          :disabled="!title.trim()"
          @click="create"
        >
          写第一本
        </el-button>
      </div>
    </div>

    <div v-if="loading" class="muted">正在打开书架…</div>

    <el-empty v-else-if="books.length === 0" description="还没有书。上面写个名字，就可以开始。">
    </el-empty>

    <div v-else class="grid" data-testid="book-list">
      <div
        v-for="book in books"
        :key="book.id"
        class="card book-card"
        data-testid="book-card"
        @click="router.push(`/books/${book.id}`)"
      >
        <strong>{{ book.title }}</strong>
        <div class="muted">{{ book.subtitle || '还没有副标题' }}</div>
        <div class="muted">创建于 {{ new Date(book.createdAt).toLocaleDateString('zh-CN') }}</div>
      </div>
    </div>
  </section>
</template>
