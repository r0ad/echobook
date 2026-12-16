<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import type { Book, TrashedBook } from '../api/types'
import EmptyState from '../components/EmptyState.vue'
import PageHeader from '../components/PageHeader.vue'
import SectionCard from '../components/SectionCard.vue'

const router = useRouter()
const books = ref<Book[]>([])
const trashed = ref<TrashedBook[]>([])
const loading = ref(false)
const restoringId = ref('')
const deletingId = ref('')
const creating = ref(false)
const title = ref('')
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [loadedBooks, loadedTrashed] = await Promise.all([api.listBooks(), api.listTrashedBooks()])
    books.value = loadedBooks
    trashed.value = loadedTrashed
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

async function restore(book: TrashedBook) {
  if (restoringId.value || deletingId.value) return
  restoringId.value = book.id
  error.value = ''
  try {
    await api.restoreBook(book.id)
    ElMessage.success(`《${book.title}》已回到书架`)
    await load()
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    restoringId.value = ''
  }
}

async function deletePermanently(book: TrashedBook) {
  if (restoringId.value || deletingId.value) return
  try {
    await ElMessageBox.prompt(
      `永久删除后，讲述、照片、记忆和成稿都无法恢复。请输入书名「${book.title}」确认。`,
      '永久删除这本书',
      {
        type: 'warning',
        confirmButtonText: '永久删除',
        cancelButtonText: '取消',
        inputPlaceholder: book.title,
        inputValidator: (value) => value === book.title || '书名不一致，尚未删除',
      },
    )
  } catch {
    return
  }
  deletingId.value = book.id
  error.value = ''
  try {
    await api.deleteBook(book.id)
    ElMessage.success('已永久删除')
    await load()
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    deletingId.value = ''
  }
}

function purgeAt(iso: string) {
  return new Date(iso).toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric' })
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

    <SectionCard
      v-if="trashed.length"
      title="回收站"
      hint="只有书的所有者能看到这里。移到回收站的书暂时对家人隐藏；30 天内可以恢复，到期后自动永久清除。"
    >
      <div data-testid="trash-list">
        <div
          v-for="book in trashed"
          :key="book.id"
          data-testid="trash-card"
          style="display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 12px 0; border-bottom: 1px solid var(--el-border-color-lighter)"
        >
          <div>
            <div class="book-title">{{ book.title }}</div>
            <div class="book-sub">将在 {{ purgeAt(book.purgeAt) }} 自动清除</div>
          </div>
          <div style="display: flex; gap: 8px; flex-shrink: 0">
            <el-button
              :data-testid="`restore-book-${book.id}`"
              :loading="restoringId === book.id"
              :disabled="!!restoringId || !!deletingId"
              @click="restore(book)"
            >恢复</el-button>
            <el-button
              type="danger"
              plain
              :data-testid="`delete-book-${book.id}`"
              :loading="deletingId === book.id"
              :disabled="!!restoringId || !!deletingId"
              @click="deletePermanently(book)"
            >永久删除</el-button>
          </div>
        </div>
      </div>
    </SectionCard>
  </section>
</template>
