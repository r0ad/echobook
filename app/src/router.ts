import { createRouter, createWebHashHistory } from 'vue-router'

export const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', name: 'books', component: () => import('./views/BooksView.vue') },
    { path: '/books/:bookId', name: 'book', component: () => import('./views/BookView.vue') },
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
