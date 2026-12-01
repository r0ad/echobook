<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api/client'
import type { Book } from '../api/types'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'
import SectionCard from '../components/SectionCard.vue'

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

function created(iso: string) {
  return new Date(iso).toLocaleDateString('zh-CN', { year: 'numeric', month: 'long' })
}

onMounted(load)
</script>

<template>
  <section>
    <PageHeader eyebrow="EchoBook · 书架" title="书架" description="一个人的一生，从一段话开始。写下名字，就能从第一段开始。">
      <template #actions>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" class="error" type="error" :title="error" show-icon>
      <template #default>
        <el-button size="small" @click="load">重试</el-button>
      </template>
    </el-alert>

    <SectionCard title="新建一本书" hint="书名可以随时再改；先开个头，比想清楚更重要。">
      <div class="row">
        <el-input
          v-model="title"
          data-testid="new-book-title"
          placeholder="给这本书起个名字，比如「我的一生」"
          maxlength="80"
          size="large"
          style="flex: 1; min-width: 220px"
          @keyup.enter="create"
        />
        <el-button
          type="primary"
          size="large"
          data-testid="create-book"
          :loading="creating"
          :disabled="!title.trim()"
          @click="create"
        >
          写第一本
        </el-button>
      </div>
    </SectionCard>

    <div v-if="loading && books.length === 0" class="muted">正在打开书架…</div>

    <EmptyState
      v-else-if="books.length === 0"
      title="还没有书。上面写个名字，就可以开始。"
      hint="一本书只属于一家人。你可以先替父母建一本，也可以写给未来的自己。"
    />

    <div v-else class="book-grid" data-testid="book-list">
      <a
        v-for="book in books"
        :key="book.id"
        class="book-card"
        href="javascript:void(0)"
        data-testid="book-card"
        @click="router.push(`/books/${book.id}`)"
      >
        <span class="spine" aria-hidden="true"></span>
        <div>
          <div class="book-title">{{ book.title }}</div>
          <div class="book-sub">{{ book.subtitle || '还没有副标题' }}</div>
        </div>
        <div class="book-meta">
          <span>{{ created(book.createdAt) }}</span>
          <span>开始讲述 →</span>
        </div>
      </a>
    </div>
  </section>
</template>
