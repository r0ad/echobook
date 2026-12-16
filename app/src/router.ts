import { createRouter, createWebHashHistory } from 'vue-router'
import { useAuthStore } from './stores/auth'

export const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/login', name: 'login', component: () => import('./views/LoginView.vue') },
    { path: '/capture/:token', name: 'capture', component: () => import('./views/GuestCaptureView.vue') },
    { path: '/', name: 'books', component: () => import('./views/BooksView.vue') },
    {
      path: '/account/activity',
      name: 'account-activity',
      component: () => import('./views/AuditLogView.vue'),
    },
    { path: '/books/:bookId', name: 'book', component: () => import('./views/BookView.vue') },
    { path: '/books/:bookId/members', name: 'members', component: () => import('./views/MembersView.vue') },
    { path: '/invite/:token', name: 'invite', component: () => import('./views/InviteAcceptView.vue') },
    {
      path: '/books/:bookId/conversation',
      name: 'conversation',
      component: () => import('./views/ConversationView.vue'),
    },
    {
      path: '/books/:bookId/memory',
      name: 'memory',
      component: () => import('./views/MemoryView.vue'),
    },
    {
      path: '/books/:bookId/draft',
      name: 'draft',
      component: () => import('./views/DraftView.vue'),
    },
    {
      path: '/books/:bookId/outline',
      name: 'outline',
      component: () => import('./views/OutlineView.vue'),
    },
    {
      path: '/books/:bookId/preview',
      name: 'preview',
      component: () => import('./views/PreviewView.vue'),
    },
  ],
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.name === 'login') {
    return auth.isAuthenticated ? { name: 'books' } : true
  }
  if (to.name === 'capture') return true
  if (!auth.isAuthenticated) {
    return { name: 'login', query: { next: to.fullPath } }
  }
  return true
})
