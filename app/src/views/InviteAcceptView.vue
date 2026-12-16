<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import PageHeader from '../components/PageHeader.vue'

const route = useRoute()
const router = useRouter()
const loading = ref(true)
const error = ref('')

onMounted(async () => {
  try {
    const { bookId } = await api.acceptInvite(String(route.params.token))
    ElMessage.success('已加入这本书')
    await router.replace(`/books/${bookId}`)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <section>
    <PageHeader eyebrow="家庭协作" title="接受邀请" description="接受后你会以邀请中约定的角色加入这本书。" />
    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />
    <div v-else-if="loading" class="muted">正在接受邀请…</div>
    <el-button v-if="error" @click="router.push('/')">回到我的书架</el-button>
  </section>
</template>
