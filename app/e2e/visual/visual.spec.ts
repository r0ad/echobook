import { test, expect, type Page, type Route } from '@playwright/test'

const BOOK = {
  id: 'b-visual',
  title: '我的一生',
  subtitle: '口述回忆录',
  dedication: '给家人留一份可以翻开的人生',
  createdAt: '2024-03-01T08:00:00Z',
}

const STORY = {
  id: 's-visual',
  bookId: BOOK.id,
  content: '小时候最难忘的事，是跟着父亲去城南电影院。那天下着小雨，他把外套披在我身上。',
  wordCount: 39,
  status: 'done',
  createdAt: '2024-03-02T08:00:00Z',
}

const CONVERSATION = { id: 'c-visual', bookId: BOOK.id, storytellerId: 'u-visual', state: 'asking' }
const MESSAGES = [
  { id: 'm1', conversationId: CONVERSATION.id, turnId: 't1', role: 'assistant', content: '那天的电影院，门口是什么样子？', createdAt: '2024-03-02T08:01:00Z' },
  { id: 'm2', conversationId: CONVERSATION.id, turnId: 't1', role: 'user', content: '门口有两棵梧桐，雨落在叶子上的声音很清楚。', createdAt: '2024-03-02T08:02:00Z' },
]

const MEMORY = {
  id: 'mem-visual',
  type: 'place',
  value: '城南电影院',
  quote: '跟着父亲去城南电影院',
  status: 'pending',
}

const DRAFT = {
  id: 'd-visual',
  storyId: STORY.id,
  version: 1,
  title: '城南电影院',
  status: 'draft',
  paragraphs: [
    {
      orderNo: 0,
      text: '小时候最难忘的事，是跟着父亲去城南电影院。那天下着小雨，他把外套披在我身上。',
      sourceQuote: '跟着父亲去城南电影院',
      needsConfirmation: false,
    },
  ],
}

const FINAL = {
  storyId: STORY.id,
  confirmed: true,
  source: 'DRAFT',
  draftId: DRAFT.id,
  draftVersion: 1,
  revision: 1,
  confirmedBy: 'u-visual',
  confirmedAt: '2024-03-03T08:00:00Z',
}

const OUTLINE = {
  bookId: BOOK.id,
  version: 1,
  totalStories: 1,
  chapters: [{ theme: 'childhood', title: '童年', count: 1 }],
  gaps: ['homeland', 'parents', 'school'],
}

async function mockApi(page: Page) {
  await page.route('**/api/v1/**', async (route: Route) => {
    const url = new URL(route.request().url())
    const path = url.pathname
    const method = route.request().method()

    if (path === '/api/v1/meta') {
      return route.fulfill({ json: { code: '0', message: 'ok', data: { app: 'echobook', version: '0.1.0' } } })
    }
    if (path === '/api/v1/auth/me') {
      return route.fulfill({ json: { code: '0', data: { id: 'u-visual', email: 'demo@echobook.local', displayName: '演示用户' } } })
    }
    if (path === '/api/v1/books' && method === 'GET') {
      return route.fulfill({ json: { code: '0', data: [BOOK] } })
    }
    if (path === `/api/v1/books/${BOOK.id}`) {
      return route.fulfill({ json: { code: '0', data: BOOK } })
    }
    if (path === `/api/v1/books/${BOOK.id}/stories`) {
      return route.fulfill({ json: { code: '0', data: [STORY] } })
    }
    if (path === `/api/v1/books/${BOOK.id}/assets`) {
      return route.fulfill({ json: { code: '0', data: [] } })
    }
    if (path === `/api/v1/books/${BOOK.id}/finals`) {
      return route.fulfill({ json: { code: '0', data: [FINAL] } })
    }
    if (path === `/api/v1/books/${BOOK.id}/memories`) {
      return route.fulfill({ json: { code: '0', data: [MEMORY] } })
    }
    if (path === `/api/v1/books/${BOOK.id}/outline`) {
      return route.fulfill({ json: { code: '0', data: OUTLINE } })
    }
    if (path === `/api/v1/books/${BOOK.id}/conversations` && method === 'POST') {
      return route.fulfill({ json: { code: '0', data: CONVERSATION } })
    }
    if (path === `/api/v1/conversations/${CONVERSATION.id}`) {
      return route.fulfill({ json: { code: '0', data: { conversation: CONVERSATION, messages: MESSAGES } } })
    }
    if (path === `/api/v1/stories/${STORY.id}/drafts`) {
      return route.fulfill({ json: { code: '0', data: [{ id: DRAFT.id, version: 1, title: DRAFT.title }] } })
    }
    if (path === `/api/v1/drafts/${DRAFT.id}`) {
      return route.fulfill({ json: { code: '0', data: DRAFT } })
    }
    return route.fulfill({ json: { code: '0', data: null } })
  })
}

async function asVisitor(page: Page) {
  await page.addInitScript(() => {
    localStorage.setItem('echobook.token', 'visual-token')
    localStorage.setItem(
      'echobook.user',
      JSON.stringify({ id: 'u-visual', email: 'demo@echobook.local', displayName: '演示用户' }),
    )
  })
  await mockApi(page)
}

const shot = { animations: 'disabled' as const, caret: 'hide' as const, maxDiffPixelRatio: 0.02 }

test.describe('视觉基线 · 桌面', () => {
  test('登录页', async ({ page }) => {
    await mockApi(page)
    await page.goto('/#/login')
    await expect(page.getByRole('heading', { name: '回声册' })).toBeVisible()
    await expect(page).toHaveScreenshot('desktop-login.png', shot)
  })

  test('书架', async ({ page }) => {
    await asVisitor(page)
    await page.goto('/#/')
    await expect(page.getByRole('heading', { name: '书架' })).toBeVisible()
    await expect(page).toHaveScreenshot('desktop-books.png', shot)
  })

  test('讲述', async ({ page }) => {
    await asVisitor(page)
    await page.goto(`/#/books/${BOOK.id}`)
    await expect(page.getByRole('heading', { name: '我的一生' })).toBeVisible()
    await expect(page).toHaveScreenshot('desktop-book.png', shot)
  })

  test('会话', async ({ page }) => {
    await asVisitor(page)
    await page.goto(`/#/books/${BOOK.id}/conversation`)
    await expect(page.getByTestId('message-list')).toBeVisible()
    await expect(page).toHaveScreenshot('desktop-conversation.png', shot)
  })

  test('记忆', async ({ page }) => {
    await asVisitor(page)
    await page.goto(`/#/books/${BOOK.id}/memory`)
    await expect(page.getByTestId('memory-item').first()).toBeVisible()
    await expect(page).toHaveScreenshot('desktop-memory.png', shot)
  })

  test('成稿', async ({ page }) => {
    await asVisitor(page)
    await page.goto(`/#/books/${BOOK.id}/draft?storyId=${STORY.id}`)
    await expect(page.getByTestId('draft-paragraph').first()).toBeVisible()
    await expect(page).toHaveScreenshot('desktop-draft.png', shot)
  })

  test('目录', async ({ page }) => {
    await asVisitor(page)
    await page.goto(`/#/books/${BOOK.id}/outline`)
    await expect(page.getByTestId('chapter-item').first()).toBeVisible()
    await expect(page).toHaveScreenshot('desktop-outline.png', shot)
  })

  test('预览空态', async ({ page }) => {
    await asVisitor(page)
    await page.goto(`/#/books/${BOOK.id}/preview`)
    await expect(page.getByRole('heading', { name: '先看看，它作为一本书的样子' })).toBeVisible()
    await expect(page).toHaveScreenshot('desktop-preview.png', shot)
  })
})

test.describe('视觉基线 · 移动', () => {
  test.use({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true })

  test('书架', async ({ page }) => {
    await asVisitor(page)
    await page.goto('/#/')
    await expect(page.locator('.mobile-tabbar')).toBeVisible()
    await expect(page).toHaveScreenshot('mobile-books.png', shot)
  })

  test('讲述', async ({ page }) => {
    await asVisitor(page)
    await page.goto(`/#/books/${BOOK.id}`)
    await expect(page.getByRole('heading', { name: '我的一生' })).toBeVisible()
    await expect(page).toHaveScreenshot('mobile-book.png', shot)
  })

  test('记忆', async ({ page }) => {
    await asVisitor(page)
    await page.goto(`/#/books/${BOOK.id}/memory`)
    await expect(page.getByTestId('memory-item').first()).toBeVisible()
    await expect(page).toHaveScreenshot('mobile-memory.png', shot)
  })

  test('目录', async ({ page }) => {
    await asVisitor(page)
    await page.goto(`/#/books/${BOOK.id}/outline`)
    await expect(page.getByTestId('chapter-item').first()).toBeVisible()
    await expect(page).toHaveScreenshot('mobile-outline.png', shot)
  })
})
