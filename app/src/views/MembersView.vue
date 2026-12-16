<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api } from '../api/client'
import type { BookMember, MemberRole } from '../api/types'
import { useAuthStore } from '../stores/auth'
import PageHeader from '../components/PageHeader.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const bookId = computed(() => String(route.params.bookId))
const members = ref<BookMember[]>([])
const loading = ref(true)
const error = ref('')
const email = ref('')
const newRole = ref<MemberRole>('COLLABORATOR')
const adding = ref(false)
const inviteLink = ref('')
const inviting = ref(false)

const roleLabels: Record<MemberRole, string> = {
  OWNER: '所有者',
  COLLABORATOR: '协作者（可讲述、整理、成稿和管理内容）',
  STORYTELLER: '讲述者（可添加讲述与照片）',
  READER: '读者（只读）',
}
const roleOptions: MemberRole[] = ['COLLABORATOR', 'STORYTELLER', 'READER']
const isOwner = computed(() => members.value.some((m) => m.role === 'OWNER' && m.userId === auth.user?.id))
const memberName = computed(() => (member: BookMember) => {
  const name = member.displayName || member.email || `成员 ${member.userId.slice(0, 8)}`
  if (member.userId === auth.user?.id) return `${name}（我）`
  return name
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    members.value = await api.listMembers(bookId.value)
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

async function addMember() {
  const address = email.value.trim()
  if (!address || adding.value) return
  adding.value = true
  error.value = ''
  try {
    await api.addMember(bookId.value, address, newRole.value)
    email.value = ''
    ElMessage.success('已把成员加入这本书')
    await load()
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    adding.value = false
  }
}

async function changeRole(member: BookMember, role: MemberRole) {
  error.value = ''
  try {
    await api.changeMemberRole(bookId.value, member.userId, role)
    ElMessage.success('成员角色已更新')
    await load()
  } catch (e) {
    error.value = (e as Error).message
    await load()
  }
}

async function removeMember(member: BookMember) {
  try {
    await ElMessageBox.confirm('移出后，这位成员将无法再查看或编辑这本书的内容。', '移出成员', {
      type: 'warning',
      confirmButtonText: '移出',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  error.value = ''
  try {
    await api.removeMember(bookId.value, member.userId)
    ElMessage.success('已移出成员')
    await load()
  } catch (e) {
    error.value = (e as Error).message
  }
}

async function createInvite() {
  inviting.value = true
  error.value = ''
  try {
    const created = await api.createInvite(bookId.value, newRole.value, 72)
    inviteLink.value = `${window.location.origin}${window.location.pathname}#/invite/${created.token}`
    try {
      await navigator.clipboard.writeText(inviteLink.value)
      ElMessage.success('邀请链接已生成并复制，72 小时内有效且只能使用一次')
    } catch {
      ElMessage.success('邀请链接已生成，72 小时内有效且只能使用一次；请手动复制')
    }
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    inviting.value = false
  }
}

onMounted(load)
</script>

<template>
  <section>
    <PageHeader eyebrow="家庭协作" title="一起写这本书" description="邀请家人加入，再按分工分配角色。只有所有者可以添加、调整或移出成员。">
      <template #actions>
        <el-button @click="router.push(`/books/${bookId}`)">回到这本书</el-button>
      </template>
    </PageHeader>
    <el-alert v-if="error" class="error" type="error" :title="error" show-icon />
    <div class="card">
      <div v-if="loading" class="muted">正在加载成员…</div>
      <template v-else>
        <div v-if="isOwner" class="member-add">
          <el-input v-model="email" data-testid="member-email" placeholder="已注册成员的邮箱" @keyup.enter="addMember" />
          <el-select v-model="newRole" data-testid="member-new-role" aria-label="新成员角色">
            <el-option v-for="role in roleOptions" :key="role" :label="roleLabels[role]" :value="role" />
          </el-select>
          <el-button type="primary" data-testid="add-member" :loading="adding" :disabled="!email.trim()" @click="addMember">添加成员</el-button>
          <el-button data-testid="create-invite" :loading="inviting" @click="createInvite">生成一次性邀请链接</el-button>
        </div>
        <div v-if="isOwner && inviteLink" class="member-add">
          <el-input :model-value="inviteLink" data-testid="invite-link" readonly aria-label="一次性邀请链接" />
        </div>
        <p v-if="isOwner" class="muted">可以直接按已注册邮箱添加成员，也可以用上方选中的角色生成一次性邀请链接（72 小时内有效）。</p>
        <table class="member-table">
          <thead><tr><th>成员</th><th>角色</th><th v-if="isOwner">操作</th></tr></thead>
          <tbody>
            <tr v-for="member in members" :key="member.userId" :data-testid="`member-row-${member.userId}`">
              <td>
                <div>{{ memberName(member) }}</div>
                <div v-if="member.email && member.email !== memberName(member)" class="muted">{{ member.email }}</div>
              </td>
              <td>
                <el-select
                  v-if="isOwner && member.role !== 'OWNER'"
                  :model-value="member.role"
                  :data-testid="`member-role-${member.userId}`"
                  aria-label="成员角色"
                  @change="(role: MemberRole) => changeRole(member, role)"
                >
                  <el-option v-for="role in roleOptions" :key="role" :label="roleLabels[role]" :value="role" />
                </el-select>
                <span v-else>{{ roleLabels[member.role] }}</span>
              </td>
              <td v-if="isOwner">
                <el-button v-if="member.role !== 'OWNER'" size="small" type="danger" plain @click="removeMember(member)">移出</el-button>
                <span v-else class="muted">所有者不可移出</span>
              </td>
            </tr>
          </tbody>
        </table>
      </template>
    </div>
  </section>
</template>

<style scoped>
.member-add { display: flex; gap: 12px; margin-bottom: 12px; flex-wrap: wrap; }
.member-add .el-input { flex: 1 1 240px; }
.member-add .el-select { width: 220px; }
.member-table { width: 100%; border-collapse: collapse; }
.member-table th, .member-table td { text-align: left; padding: 12px 8px; border-bottom: 1px solid var(--el-border-color-lighter); }
.member-table .el-select { width: min(100%, 360px); }
</style>
