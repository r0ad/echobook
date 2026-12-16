import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

const API_BASE = process.env.ECHOBOOK_E2E_API_BASE || 'http://127.0.0.1:18082'

interface ApiEnvelope<T> {
  code: string
  message: string
  data: T
}

interface Session {
  token: string
  user: { id: string; email: string; displayName: string }
}

interface StoryRow {
  id: string
  content: string
}

interface OutlineRow {
  version: number
  createdAt?: string
  chapters: { theme: string; title: string; stories: { id: string }[] }[]
}

const STORY_TEXTS = {
  a: '小时候最盼过年，我和玩伴捉鱼，还收到了压岁钱。',
  b: '童年时我最爱跟着儿时玩伴放牛，那段日子简单又快乐。',
  c: '工作以后我进厂上班，跟着师傅学手艺，第一次领工资很开心。',
  d: '后来我开店做生意，创业那几年虽然辛苦，但每天都有奔头。',
}

async function api<T>(
  request: APIRequestContext,
  token: string,
  path: string,
  options: { method?: string; data?: unknown } = {},
): Promise<T> {
  const response = await request.fetch(`${API_BASE}${path}`, {
    method: options.method ?? 'GET',
    headers: { Authorization: `Bearer ${token}` },
    data: options.data,
  })
  const raw = await response.text()
  expect(response.ok(), `${options.method ?? 'GET'} ${path} → ${response.status()} ${raw}`).toBeTruthy()
  const envelope = JSON.parse(raw) as ApiEnvelope<T>
  expect(envelope.code).toBe('0')
  return envelope.data
}

async function draftStoryIds(page: Page, chapter: string) {
  return page
    .getByTestId(`draft-chapter-${chapter}`)
    .locator('[data-testid^="story-item-"]')
    .evaluateAll((items) =>
      items.map((item) => (item.getAttribute('data-testid') || '').replace('story-item-', '')),
    )
}

function withoutCreatedAt(outline: OutlineRow) {
  const { createdAt: _createdAt, ...content } = outline
  return content
}

test('organizes outline chapters and stories in the browser, preserves old versions, and keeps a stale draft on conflict', async ({
  page,
  request,
}) => {
  const runId = Date.now().toString(36)
  const bookTitle = `编排验收-${runId}`
  const login = await request.post(`${API_BASE}/api/v1/auth/login`, {
    data: { email: 'demo@echobook.local', password: 'demo1234' },
  })
  expect(login.ok()).toBeTruthy()
  const session = ((await login.json()) as ApiEnvelope<Session>).data

  await page.goto('/')
  await page.evaluate((value) => localStorage.setItem('echobook.token', value), session.token)
  await page.reload()
  await expect(page.getByTestId('new-book-title')).toBeVisible()

  // 真实界面建书、投四段两主题的讲述。
  await page.getByTestId('new-book-title').fill(bookTitle)
  await page.getByTestId('create-book').click()
  await expect(page).toHaveURL(/#\/books\/[^/]+$/)
  await expect(page.getByTestId('story-input')).toBeVisible()
  for (const [index, text] of Object.values(STORY_TEXTS).entries()) {
    await page.getByTestId('story-input').fill(text)
    await page.getByTestId('save-story').click()
    await expect(page.locator('[data-testid="story-item"]')).toHaveCount(index + 1)
  }

  const books = await api<{ id: string; title: string }[]>(request, session.token, '/api/v1/books')
  const book = books.find((item) => item.title === bookTitle)
  expect(book, '通过界面创建的书应能从接口读到').toBeTruthy()
  const bookId = book!.id
  const stories = await api<StoryRow[]>(request, session.token, `/api/v1/books/${bookId}/stories`)
  const storyId = (text: string) => {
    const found = stories.find((story) => story.content === text)
    expect(found, `讲述应已保存：${text}`).toBeTruthy()
    return found!.id
  }
  const a = storyId(STORY_TEXTS.a)
  const b = storyId(STORY_TEXTS.b)
  const c = storyId(STORY_TEXTS.c)
  const d = storyId(STORY_TEXTS.d)
  const outlinePath = `/api/v1/books/${bookId}/outline`

  // 从书页进入目录并生成第一版。
  await page.getByRole('button', { name: '整理成书' }).click()
  await expect(page).toHaveURL(/#\/books\/[^/]+\/outline$/)
  await page.getByTestId('generate-outline').click()
  await expect(page.getByTestId('chapter-item')).toHaveCount(2)
  const initial = await api<OutlineRow>(request, session.token, outlinePath)
  expect(initial.version).toBe(1)
  expect(initial.chapters.map((chapter) => chapter.theme)).toEqual(['childhood', 'career'])
  expect(initial.chapters[0].stories.map((story) => story.id)).toEqual([a, b])
  expect(initial.chapters[1].stories.map((story) => story.id)).toEqual([c, d])

  await page.getByTestId('edit-outline').click()
  const editor = page.getByTestId('outline-editor')
  await expect(editor).toBeVisible()
  await expect(page.getByTestId(`story-item-${a}`)).toContainText('小时候最盼过年')

  // 调整章顺序与标题；对同章讲述前后移动，恢复原顺序。
  await page.getByTestId('chapter-down-childhood').click()
  await expect(page.locator('[data-testid^="draft-chapter-"]').first()).toHaveAttribute(
    'data-testid',
    'draft-chapter-career',
  )
  const childhoodDraft = page.getByTestId('draft-chapter-childhood')
  const careerDraft = page.getByTestId('draft-chapter-career')
  await childhoodDraft.locator('.outline-title-input input').fill('小时候的夏天')
  await careerDraft.locator('.outline-title-input input').fill('工作以后')
  await page.getByTestId(`story-up-${b}`).click()
  await expect.poll(() => draftStoryIds(page, 'childhood')).toEqual([b, a])
  await page.getByTestId(`story-down-${b}`).click()
  await expect.poll(() => draftStoryIds(page, 'childhood')).toEqual([a, b])

  // 跨章拖到职业章第一篇前面：职业章 [a,c,d]；再用「后移」把 a 挪到 c 后面。
  const dragSource = await page.getByTestId(`story-item-${a}`).boundingBox()
  const dragTarget = await page.getByTestId(`story-item-${c}`).boundingBox()
  expect(dragSource && dragTarget).toBeTruthy()
  await page.mouse.move(dragSource!.x + dragSource!.width / 2, dragSource!.y + dragSource!.height / 2)
  await page.mouse.down()
  await page.mouse.move(dragSource!.x + dragSource!.width / 2 + 8, dragSource!.y + dragSource!.height / 2, {
    steps: 4,
  })
  await page.mouse.move(dragTarget!.x + dragTarget!.width / 2, dragTarget!.y + dragTarget!.height / 2, {
    steps: 12,
  })
  await page.waitForTimeout(100)
  await page.mouse.up()
  await expect.poll(() => draftStoryIds(page, 'childhood')).toEqual([b])
  await expect.poll(() => draftStoryIds(page, 'career')).toEqual([a, c, d])
  await page.getByTestId(`story-down-${a}`).click()
  await expect.poll(() => draftStoryIds(page, 'career')).toEqual([c, a, d])

  // 用目标章下拉把 d 追加到童年章末尾。
  await page.getByTestId(`story-item-${d}`).locator('.el-select').click()
  const dropping = page.locator('.el-select-dropdown:visible')
  await expect(dropping).toBeVisible()
  await dropping.locator('.el-select-dropdown__item').filter({ hasText: /^童年$/ }).click()
  await expect.poll(() => draftStoryIds(page, 'childhood')).toEqual([b, d])
  await expect.poll(() => draftStoryIds(page, 'career')).toEqual([c, a])

  await page.getByTestId('save-outline').click()
  await expect(editor).toHaveCount(0)
  await expect(page.getByText(/v2 · 4 段 · 2 章/)).toBeVisible()
  const saved = await api<OutlineRow>(request, session.token, outlinePath)
  expect(saved.version).toBe(2)
  expect(saved.chapters.map((chapter) => [chapter.theme, chapter.title])).toEqual([
    ['career', '工作以后'],
    ['childhood', '小时候的夏天'],
  ])
  expect(saved.chapters.map((chapter) => chapter.stories.map((story) => story.id))).toEqual([
    [c, a],
    [b, d],
  ])
  const oldVersion = await api<OutlineRow>(request, session.token, `${outlinePath}?version=1`)
  expect(oldVersion).toEqual(initial)

  // 刷新仍读回第二版；重新打开编辑器篇目顺序也还在。
  await page.reload()
  await expect(page.getByText(/v2 · 4 段 · 2 章/)).toBeVisible()
  await expect(page.locator('[data-testid="chapter-item"]').first()).toContainText('工作以后')
  await expect(page.locator('[data-testid="chapter-item"]').nth(1)).toContainText('小时候的夏天')
  await page.getByTestId('edit-outline').click()
  await expect.poll(() => draftStoryIds(page, 'career')).toEqual([c, a])
  await expect.poll(() => draftStoryIds(page, 'childhood')).toEqual([b, d])
  await page.getByTestId('cancel-outline').click()

  // 另一处先基于 v2 保存 v3；旧标签页继续改草稿再保存，应得到 409 且草稿、v3 都不丢。
  await page.getByTestId('edit-outline').click()
  await page.getByTestId('draft-chapter-childhood').locator('.outline-title-input input').fill('不会保存的草稿')
  const otherSide = await api<OutlineRow>(request, session.token, outlinePath, {
    method: 'PUT',
    data: {
      baseVersion: saved.version,
      chapters: saved.chapters.map((chapter) => ({
        theme: chapter.theme,
        title: chapter.theme === 'childhood' ? '另一端的修订' : chapter.title,
        storyIds: chapter.stories.map((story) => story.id),
      })),
    },
  })
  expect(otherSide.version).toBe(3)

  await page.getByTestId('save-outline').click()
  await expect(editor.getByText('目录已有更新版本，请重新载入')).toBeVisible()
  await expect(editor).toBeVisible()
  await expect(page.getByTestId('draft-chapter-childhood').locator('.outline-title-input input')).toHaveValue(
    '不会保存的草稿',
  )
  const reloadButton = page.getByTestId('reload-outline')
  await expect(reloadButton).toBeVisible()
  await expect(page.getByTestId('save-outline')).toBeDisabled()
  const afterConflict = await api<OutlineRow>(request, session.token, outlinePath)
  expect(withoutCreatedAt(afterConflict)).toEqual(withoutCreatedAt(otherSide))
  expect(afterConflict.chapters[1].title).toBe('另一端的修订')
  expect((await api<OutlineRow>(request, session.token, `${outlinePath}?version=2`)).chapters[1].title).toBe(
    '小时候的夏天',
  )

  await reloadButton.click()
  await expect(editor).toHaveCount(0)
  await expect(page.getByText(/v3 · 4 段 · 2 章/)).toBeVisible()
  await expect(page.locator('[data-testid="chapter-item"]').nth(1)).toContainText('另一端的修订')
  expect(withoutCreatedAt(await api<OutlineRow>(request, session.token, outlinePath))).toEqual(
    withoutCreatedAt(otherSide),
  )
  expect(await api<OutlineRow>(request, session.token, `${outlinePath}?version=1`)).toEqual(initial)
})
