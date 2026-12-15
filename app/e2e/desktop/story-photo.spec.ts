import { expect, test, type Page } from '@playwright/test'
import path from 'node:path'

const API = 'http://127.0.0.1:18080/api/v1'

async function createBookInUi(page: Page, prefix: string): Promise<string> {
  await page.goto('/')
  await expect(page.getByRole('heading', { name: '书架' })).toBeVisible()
  await page.getByTestId('new-book-title').fill(`${prefix}-${Date.now()}`)
  await page.getByTestId('create-book').click()
  await expect(page).toHaveURL(/\/books\/[^/]+$/)
  await expect(page.getByRole('heading', { name: new RegExp(`^${prefix}`) })).toBeVisible()
  const match = page.url().match(/\/books\/([^/]+)$/)
  expect(match, `当前地址应包含书号：${page.url()}`).toBeTruthy()
  return match![1]
}

function imageDecoded(page: Page) {
  return page
    .getByTestId('asset-thumb')
    .first()
    .evaluate((node) => {
      const image = node as HTMLImageElement
      return image.complete && image.naturalWidth > 0 && image.naturalHeight > 0
    })
}

test('讲述页照片：带认证取回并实际解码，刷新后仍在，且不串到其他书', async ({ page, request }) => {
  const consoleErrors: string[] = []
  page.on('console', (message) => {
    if (message.type() === 'error') {
      consoleErrors.push(`${message.text()} @ ${message.location().url}`)
    }
  })
  const assetGets: { status: number; authorization: string }[] = []
  const failedResponses: string[] = []
  page.on('response', (response) => {
    const url = new URL(response.url())
    if (response.status() >= 400 && url.pathname !== '/favicon.ico') {
      failedResponses.push(`${response.status()} ${url.pathname}`)
    }
    if (response.request().method() === 'GET' && /^\/api\/v1\/assets\/[^/]+$/.test(url.pathname)) {
      assetGets.push({
        status: response.status(),
        authorization: response.request().headers()['authorization'] ?? '',
      })
    }
  })

  const bookId = await createBookInUi(page, '照片回归')
  const photo = path.join(process.cwd(), 'e2e', 'fixtures', 'photo.png')
  await page.getByTestId('photo-input').setInputFiles(photo)

  const thumb = page.getByTestId('asset-thumb')
  await expect(thumb).toHaveCount(1)
  await expect(page.getByText('照片已上传', { exact: true })).toBeVisible()
  await expect.poll(() => imageDecoded(page)).toBe(true)
  await expect(page.locator('.photo-strip figcaption')).toContainText('photo.png')
  await expect(page.getByTestId('photo-error')).toHaveCount(0)
  await expect.poll(() => assetGets.length).toBeGreaterThan(0)
  expect(assetGets.every((item) => item.status === 200)).toBe(true)
  expect(assetGets.every((item) => item.authorization.startsWith('Bearer '))).toBe(true)

  // 刷新或重新进入讲述页：照片来自服务端列表，而不是上传时的内存数组。
  const getsBeforeReload = assetGets.length
  await page.reload()
  await expect(thumb).toHaveCount(1)
  await expect.poll(() => imageDecoded(page)).toBe(true)
  await expect(page.locator('.photo-strip figcaption')).toContainText('photo.png')
  await expect(page.getByTestId('photo-error')).toHaveCount(0)
  await expect.poll(() => assetGets.length).toBeGreaterThan(getsBeforeReload)
  expect(assetGets.every((item) => item.status === 200)).toBe(true)
  expect(assetGets.every((item) => item.authorization.startsWith('Bearer '))).toBe(true)
  expect(
    // favicon.ico 的 404 是现有独立静态资源问题，不属于照片链路的网络失败。
    consoleErrors.filter((text) => !text.includes('/favicon.ico')),
    '页面出现照片链路相关的 console error',
  ).toEqual([])
  expect(
    failedResponses,
    `页面收到失败响应：${failedResponses.join(', ')}`,
  ).toEqual([])

  // 同一账号的另一本书没有上传照片：讲述页不应出现这本书的照片。
  const token = await page.evaluate(() => localStorage.getItem('echobook.token'))
  expect(token).toBeTruthy()
  const otherBook = await request.post(`${API}/books`, {
    headers: { Authorization: `Bearer ${token}` },
    data: { title: `照片另一册-${Date.now()}`, subtitle: '口述回忆录' },
  })
  expect(otherBook.ok(), `创建另一本书失败：${otherBook.status()} ${await otherBook.text()}`).toBeTruthy()
  const otherBookId = ((await otherBook.json()).data as { id: string }).id
  expect(otherBookId).not.toBe(bookId)
  await page.goto(`/#/books/${otherBookId}`)
  await page.reload()
  await expect(page.getByRole('heading', { name: /^照片另一册/ })).toBeVisible()
  await expect(page.getByTestId('asset-thumb')).toHaveCount(0)
  await expect(page.getByTestId('asset-loading')).toHaveCount(0)
  await expect(page.getByText('P1 先支持 JPEG/PNG，单张不超过 10MB。')).toBeVisible()
})

test('上传成功但缩略图取回失败：显示可读错误、不提示成功，刷新后恢复', async ({ page }) => {
  await createBookInUi(page, '照片失败回归')
  const routePattern = '**/api/v1/assets/*'
  await page.route(routePattern, (route) =>
    route.fulfill({
      status: 503,
      contentType: 'application/json',
      body: JSON.stringify({
        code: 'EB-50000',
        message: '图片服务暂时不可用',
        data: null,
        requestId: 'req-photo-failed',
      }),
    }),
  )

  const photo = path.join(process.cwd(), 'e2e', 'fixtures', 'photo.png')
  await page.getByTestId('photo-input').setInputFiles(photo)

  await expect(page.getByTestId('photo-error')).toBeVisible()
  await expect(page.getByTestId('photo-error')).toContainText('照片加载失败')
  await expect(page.getByText('照片已保存，但缩略图加载失败：图片服务暂时不可用')).toBeVisible()
  await expect(page.locator('.el-message--success')).toHaveCount(0)
  await expect(page.getByTestId('asset-failed')).toHaveCount(1)
  await expect(page.getByTestId('asset-thumb')).toHaveCount(0)
  await expect(page.locator('.photo-strip figcaption')).toContainText('photo.png')

  await page.unroute(routePattern)
  await page.reload()
  const thumb = page.getByTestId('asset-thumb')
  await expect(thumb).toHaveCount(1)
  await expect.poll(() => imageDecoded(page)).toBe(true)
  await expect(page.getByTestId('photo-error')).toHaveCount(0)
  await expect(page.locator('.photo-strip figcaption')).toContainText('photo.png')
})

test('照片列表暂时失败时，书的标题和已有篇目仍然可见', async ({ page }) => {
  const bookId = await createBookInUi(page, '照片列表故障回归')
  const storyText = '照片列表故障时，这段带着雨声的讲述也应该留在书页上。'
  await page.getByTestId('story-input').fill(storyText)
  await page.getByTestId('save-story').click()
  await expect(page.getByTestId('story-item')).toHaveCount(1)

  const listPattern = `**/api/v1/books/${bookId}/assets`
  await page.route(listPattern, async (route) => {
    if (route.request().method() !== 'GET') {
      await route.continue()
      return
    }
    await route.fulfill({
      status: 500,
      contentType: 'application/json',
      body: JSON.stringify({
        code: 'EB-50000',
        message: '照片列表暂时不可用',
        data: null,
        requestId: 'req-list-failed',
      }),
    })
  })

  await page.reload()
  await expect(page.getByRole('heading', { name: /^照片列表故障回归/ })).toBeVisible()
  await expect(page.getByTestId('story-item')).toHaveCount(1)
  await expect(page.getByTestId('story-item')).toContainText(storyText)
  await expect(page.getByTestId('story-input')).toBeVisible()
  await expect(page.getByTestId('photo-error')).toBeVisible()
  await expect(page.getByTestId('photo-error')).toContainText('照片列表暂时无法加载，请刷新页面重试。')
  await page.unroute(listPattern)
})

test('离开讲述页时，在途照片列表不会在卸载后重建不可回收的对象 URL', async ({ page }) => {
  const photo = path.join(process.cwd(), 'e2e', 'fixtures', 'photo.png')
  await createBookInUi(page, '照片卸载回归')
  await page.getByTestId('photo-input').setInputFiles(photo)
  await expect.poll(() => imageDecoded(page)).toBe(true)

  await page.evaluate(() => {
    const active = new Set<string>()
    const create = URL.createObjectURL.bind(URL)
    const revoke = URL.revokeObjectURL.bind(URL)
    URL.createObjectURL = (blob: Blob) => {
      const url = create(blob)
      active.add(url)
      return url
    }
    URL.revokeObjectURL = (url: string) => {
      active.delete(url)
      revoke(url)
    }
    ;(window as unknown as { __activePhotoUrls: Set<string> }).__activePhotoUrls = active
  })

  // 客户端路由返回书架：旧页面卸载时，已显示照片的对象 URL 应全部回收。
  await page.getByRole('link', { name: '书架' }).first().click()
  await expect(page).toHaveURL(/\/#?\/?$/)
  await expect(page.getByTestId('book-card').first()).toBeVisible()
  expect(
    await page.evaluate(() => (window as unknown as { __activePhotoUrls: Set<string> }).__activePhotoUrls.size),
  ).toBe(0)

  let markListSeen: () => void = () => undefined
  const listSeen = new Promise<void>((resolve) => {
    markListSeen = resolve
  })
  await page.route('**/api/v1/books/*/assets', async (route) => {
    if (route.request().method() === 'GET') {
      markListSeen()
      await new Promise((resolve) => setTimeout(resolve, 700))
    }
    await route.continue()
  })

  await page.getByTestId('book-card').filter({ hasText: '照片卸载回归' }).first().click()
  await listSeen
  await page.getByRole('link', { name: '书架' }).first().click()
  await expect(page).toHaveURL(/\/#?\/?$/)
  await page.waitForTimeout(1300)
  expect(
    await page.evaluate(() => (window as unknown as { __activePhotoUrls: Set<string> }).__activePhotoUrls.size),
  ).toBe(0)
})
