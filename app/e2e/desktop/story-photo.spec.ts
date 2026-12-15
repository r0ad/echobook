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
    if (response.status() >= 400) failedResponses.push(`${response.status()} ${url.pathname}`)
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
    // favicon.ico 的 404 是现有静态资源的独立问题，不属于照片链路的网络失败。
    consoleErrors.filter((text) => !text.includes('/favicon.ico')),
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
