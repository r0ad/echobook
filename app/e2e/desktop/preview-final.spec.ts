import { readFileSync } from 'node:fs'
import { expect, test, type APIRequestContext } from '@playwright/test'

const API = 'http://127.0.0.1:18080/api/v1'

interface DraftResponse {
  id: string
  version: number
  title: string
}

async function login(request: APIRequestContext): Promise<string> {
  const response = await request.post(`${API}/auth/login`, {
    data: { email: 'demo@echobook.local', password: 'demo1234' },
  })
  expect(response.ok()).toBeTruthy()
  const body = await response.json()
  return body.data.token as string
}

async function sendJson<T>(
  request: APIRequestContext,
  token: string,
  method: 'POST' | 'PUT',
  path: string,
  data: unknown = {},
): Promise<T> {
  const response = await request.fetch(`${API}${path}`, {
    method,
    headers: { Authorization: `Bearer ${token}` },
    data,
  })
  const body = await response.json().catch(() => null)
  expect(response.ok(), `${method} ${path} -> ${response.status()} ${JSON.stringify(body)}`).toBeTruthy()
  expect(body?.code).toBe('0')
  return body?.data as T
}

async function createBook(request: APIRequestContext, token: string, title: string): Promise<string> {
  const book = await sendJson<{ id: string }>(request, token, 'POST', '/books', {
    title: `${title}-${Date.now()}`,
    subtitle: '口述回忆录',
  })
  return book.id
}

async function addStory(
  request: APIRequestContext,
  token: string,
  bookId: string,
  content: string,
): Promise<string> {
  const story = await sendJson<{ id: string }>(request, token, 'POST', `/books/${bookId}/stories`, { content })
  return story.id
}

test('预览页展示最终稿来源计数，确认新草稿后重新生成会刷新计数并可下载 PDF', async ({
  page,
  request,
}) => {
  const token = await login(request)
  const bookId = await createBook(request, token, '预览来源测试')
  const originalDraftStory = await addStory(
    request,
    token,
    bookId,
    '我小时候跟着父亲去城南电影院看电影，那天下着小雨，他把外套披在我身上。',
  )
  const firstDraft = await sendJson<DraftResponse>(
    request,
    token,
    'POST',
    `/stories/${originalDraftStory}:generate-draft`,
  )
  await sendJson(request, token, 'PUT', `/books/${bookId}/stories/${originalDraftStory}/final`, {
    source: 'DRAFT',
    draftId: firstDraft.id,
  })
  const originalStory = await addStory(
    request,
    token,
    bookId,
    '后来我离开家乡去城里读书，每逢下雨就会想起母亲在灶台前忙碌的身影。',
  )
  await sendJson(request, token, 'PUT', `/books/${bookId}/stories/${originalStory}/final`, {
    source: 'ORIGINAL',
  })
  const pendingStory = await addStory(
    request,
    token,
    bookId,
    '这些年我常常想起老屋门前的那棵枣树，还有在树下乘凉的夏夜。',
  )
  await sendJson(request, token, 'POST', `/books/${bookId}/outline:generate`)

  await page.goto(`/#/books/${bookId}/preview`)

  const summary = page.getByTestId('final-source-summary')
  await expect(summary).toBeVisible()
  await expect(page.getByTestId('final-count-draft')).toContainText('已确认成稿 1 篇')
  await expect(page.getByTestId('final-count-original')).toContainText('使用讲述原话 1 篇')
  await expect(page.getByTestId('final-count-unconfirmed')).toContainText('尚未确认，暂按原话 1 篇')
  await expect(page.getByTestId('final-count-unavailable')).toHaveCount(0)
  await expect(page.getByTestId('final-unavailable-alert')).toHaveCount(0)
  await expect(page.getByText('按当前最终稿选择生成校对预览，修改后需重新生成')).toBeVisible()
  await expect(page.getByText('精装预览')).toHaveCount(0)
  await expect(
    page.getByText('每次生成都会按当前最终稿选择重排；改了成稿或确认选择后，再点一次生成。'),
  ).toBeVisible()

  const renderButton = page.getByTestId('render-preview')
  await renderButton.click()
  const pages = page.getByTestId('preview-pages')
  await expect(pages).toBeVisible()
  const firstPageCount = Number((await pages.innerText()).match(/\d+/)?.[0] ?? 0)
  expect(firstPageCount).toBeGreaterThanOrEqual(1)
  const downloadLink = page.getByTestId('download-pdf')
  await expect(downloadLink).toBeVisible()
  const firstHref = await downloadLink.getAttribute('href')
  expect(firstHref).toMatch(/^blob:/)

  // 让第三篇暂未确认的讲述生成草稿并确认入书；页面未重新生成前计数仍是旧的。
  const pendingDraft = await sendJson<DraftResponse>(
    request,
    token,
    'POST',
    `/stories/${pendingStory}:generate-draft`,
  )
  await sendJson(request, token, 'PUT', `/books/${bookId}/stories/${pendingStory}/final`, {
    source: 'DRAFT',
    draftId: pendingDraft.id,
  })

  await renderButton.click()
  await expect(page.getByTestId('final-count-draft')).toContainText('已确认成稿 2 篇')
  await expect(page.getByTestId('final-count-original')).toContainText('使用讲述原话 1 篇')
  await expect(page.getByTestId('final-count-unconfirmed')).toContainText('尚未确认，暂按原话 0 篇')
  await expect(pages).toBeVisible()
  const secondPageCount = Number((await pages.innerText()).match(/\d+/)?.[0] ?? 0)
  expect(secondPageCount).toBeGreaterThanOrEqual(1)
  await expect(downloadLink).toBeVisible()
  const secondHref = await downloadLink.getAttribute('href')
  expect(secondHref).toMatch(/^blob:/)
  expect(secondHref).not.toBe(firstHref)

  const downloadPromise = page.waitForEvent('download')
  await downloadLink.click()
  const download = await downloadPromise
  expect(download.suggestedFilename()).toBe('preview.pdf')
  const filePath = await download.path()
  expect(filePath).toBeTruthy()
  const bytes = readFileSync(filePath as string)
  expect(bytes.subarray(0, 5).toString()).toBe('%PDF-')
  expect(bytes.length).toBeGreaterThan(1000)
})

test('预览页坏草稿引用有独立告警，409 时清掉旧 PDF 且不回退原话', async ({ page, request }) => {
  const token = await login(request)
  const bookId = await createBook(request, token, '预览坏引用测试')
  const originalStory = await addStory(
    request,
    token,
    bookId,
    '我小时候跟着父亲去城南电影院看电影，那天下着小雨，他把外套披在我身上。',
  )
  await sendJson(request, token, 'PUT', `/books/${bookId}/stories/${originalStory}/final`, {
    source: 'ORIGINAL',
  })
  const pendingStory = await addStory(
    request,
    token,
    bookId,
    '那天我只是在院子里坐了很久，什么也没说。',
  )
  const brokenDraftStory = await addStory(
    request,
    token,
    bookId,
    '后来院子里多了一把旧椅子，我常坐在那里看天色慢慢暗下来。',
  )
  await sendJson(request, token, 'POST', `/books/${bookId}/outline:generate`)

  await page.goto(`/#/books/${bookId}/preview`)
  const summary = page.getByTestId('final-source-summary')
  await expect(summary).toBeVisible()
  await expect(page.getByTestId('final-count-draft')).toContainText('已确认成稿 0 篇')
  await expect(page.getByTestId('final-count-original')).toContainText('使用讲述原话 1 篇')
  await expect(page.getByTestId('final-count-unconfirmed')).toContainText('尚未确认，暂按原话 2 篇')
  await expect(page.getByTestId('final-count-unavailable')).toHaveCount(0)

  // 先用真实后端生成一份可用预览，稍后验证失败时旧 PDF 会被清掉。
  const renderButton = page.getByTestId('render-preview')
  await renderButton.click()
  await expect(page.getByTestId('preview-pages')).toBeVisible()
  const downloadLink = page.getByTestId('download-pdf')
  await expect(downloadLink).toBeVisible()
  expect(await downloadLink.getAttribute('href')).toMatch(/^blob:/)

  // 模拟「目录外/未入目录的讲述所确认的草稿已被删」：按后端同类状态的响应契约，
  // 同时让最终稿统计与生成预览返回一致；真实后端行为由 PreviewE2ETest 覆盖。
  const finalsWithBadReference = [
    {
      storyId: originalStory,
      confirmed: true,
      source: 'ORIGINAL',
      draftId: null,
      draftVersion: null,
      revision: 1,
      confirmedBy: 'demo',
      confirmedAt: new Date().toISOString(),
    },
    {
      storyId: pendingStory,
      confirmed: false,
      source: null,
      draftId: null,
      draftVersion: null,
      revision: 0,
      confirmedBy: null,
      confirmedAt: null,
    },
    {
      storyId: brokenDraftStory,
      confirmed: false,
      source: 'DRAFT',
      draftId: 'deleted-draft',
      draftVersion: null,
      revision: 2,
      confirmedBy: 'demo',
      confirmedAt: new Date().toISOString(),
    },
  ]
  await page.route(`**/api/v1/books/${bookId}/finals`, async (route) => {
    if (route.request().method() !== 'GET') {
      await route.continue()
      return
    }
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ code: '0', message: 'ok', data: finalsWithBadReference, requestId: 'e2e-finals' }),
    })
  })
  await page.route(`**/api/v1/books/${bookId}:render-preview`, async (route) => {
    if (route.request().method() !== 'POST') {
      await route.continue()
      return
    }
    await route.fulfill({
      status: 409,
      contentType: 'application/json',
      body: JSON.stringify({
        code: 'EB-40903',
        message: '已确认的成稿不可用，请回成稿页重新确认后再生成',
        data: null,
        requestId: 'e2e-bad-final',
      }),
    })
  })

  await renderButton.click()
  await expect(page.getByTestId('preview-error')).toContainText(
    '已确认的成稿不可用，请回成稿页重新确认后再生成',
  )
  await expect(page.getByTestId('preview-pages')).toHaveCount(0)
  await expect(page.getByTestId('download-pdf')).toHaveCount(0)
  await expect(page.locator('.preview-frame')).toHaveCount(0)
  await expect(page.getByTestId('final-count-draft')).toContainText('已确认成稿 0 篇')
  await expect(page.getByTestId('final-count-original')).toContainText('使用讲述原话 1 篇')
  await expect(page.getByTestId('final-count-unconfirmed')).toContainText('尚未确认，暂按原话 1 篇')
  await expect(page.getByTestId('final-count-unavailable')).toContainText('确认成稿不可用 1 篇')
  await expect(page.getByTestId('final-unavailable-alert')).toContainText(
    '有确认成稿不可用，重新生成会失败，请回成稿页重新确认',
  )
})
