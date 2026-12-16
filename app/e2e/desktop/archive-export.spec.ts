import { expect, test, type Page } from '@playwright/test'
import { execFileSync } from 'node:child_process'
import {
  existsSync,
  mkdtempSync,
  readFileSync,
  rmSync,
} from 'node:fs'
import { tmpdir } from 'node:os'
import path from 'node:path'

const API = process.env.ECHOBOOK_E2E_API || 'http://127.0.0.1:18080/api/v1'
const DEMO_EMAIL = 'demo@echobook.local'
const DEMO_PASSWORD = 'demo1234'
const PHOTO = path.join(process.cwd(), 'e2e', 'fixtures', 'photo.png')

test.use({ storageState: { cookies: [], origins: [] } })

async function signInAndCreateBook(page: Page): Promise<{ bookId: string; title: string; token: string }> {
  await page.goto('/#/login')
  await page.getByLabel('邮箱').fill(DEMO_EMAIL)
  await page.getByLabel('密码').fill(DEMO_PASSWORD)
  await page.locator('.auth-submit').click()
  await expect(page).toHaveURL(/#\/$/)
  const token = await page.evaluate(() => localStorage.getItem('echobook.token'))
  expect(token).toBeTruthy()

  const title = `档案包回归-${Date.now()}`
  const created = await page.request.post(`${API}/books`, {
    headers: { Authorization: `Bearer ${token}` },
    data: { title, subtitle: '口述回忆录' },
  })
  expect(created.ok(), `创建书失败：${created.status()} ${await created.text()}`).toBeTruthy()
  const bookId = ((await created.json()).data as { id: string }).id
  await page.goto(`/#/books/${bookId}`)
  await expect(page.getByRole('heading', { name: title })).toBeVisible()
  return { bookId, title, token: token! }
}

test('成员在书籍页下载可携带档案包，解压后清单与原始照片都在', async ({ page, request }) => {
  const { bookId, title, token } = await signInAndCreateBook(page)
  let unpackDir = ''
  try {
    await page.getByTestId('photo-input').setInputFiles(PHOTO)
    await expect(page.getByTestId('asset-thumb')).toHaveCount(1)
    await expect(page.getByText('照片已上传', { exact: true })).toBeVisible()

    const downloadPromise = page.waitForEvent('download')
    await page.getByTestId('export-book').click()
    const download = await downloadPromise
    expect(download.suggestedFilename()).toBe(`echobook-${title}.echobook`)
    const archivePath = await download.path()
    expect(archivePath, '浏览器应把档案包真正下载到本地').toBeTruthy()
    await expect(page.getByText('档案包已导出，包含照片与文稿', { exact: true })).toBeVisible()

    unpackDir = mkdtempSync(path.join(tmpdir(), 'echobook-archive-e2e-'))
    execFileSync('tar', ['-xf', archivePath!, '-C', unpackDir])
    const manifestPath = path.join(unpackDir, 'archive.json')
    expect(existsSync(manifestPath), '档案包应有 archive.json 清单').toBe(true)
    const manifest = JSON.parse(readFileSync(manifestPath, 'utf8'))
    expect(manifest.formatVersion).toBe(2)
    expect(manifest.book.title).toBe(title)
    expect(manifest.assets).toHaveLength(1)
    expect(manifest.assets[0].filename).toBe('photo.png')
    expect(manifest.assets[0]).not.toHaveProperty('storageKey')
    expect(manifest.assets[0]).not.toHaveProperty('uploaderId')
    const packagedPhoto = path.join(unpackDir, manifest.assets[0].path)
    expect(existsSync(packagedPhoto), `清单中的照片路径应存在：${manifest.assets[0].path}`).toBe(true)
    expect(readFileSync(packagedPhoto).equals(readFileSync(PHOTO)), '包内照片应与原图逐字节一致').toBe(true)
  } finally {
    if (unpackDir) rmSync(unpackDir, { recursive: true, force: true })
    await request.delete(`${API}/books/${bookId}`, {
      headers: { Authorization: `Bearer ${token}` },
    })
  }
})

test('档案包下载失败时显示错误，不谎报导出成功', async ({ page, request }) => {
  const { bookId, token } = await signInAndCreateBook(page)
  try {
    await page.route('**/api/v1/books/*/archive', (route) =>
      route.fulfill({
        status: 503,
        contentType: 'application/json',
        body: JSON.stringify({
          code: 'EB-50300',
          message: '档案服务暂时不可用',
          data: null,
          requestId: 'req-archive-failed',
        }),
      }),
    )

    await page.getByTestId('export-book').click()
    await expect(page.getByText('档案服务暂时不可用', { exact: true })).toBeVisible()
    await expect(page.getByText('档案包已导出，包含照片与文稿')).toHaveCount(0)
    await expect(page.getByTestId('export-book')).toBeEnabled()
  } finally {
    await request.delete(`${API}/books/${bookId}`, {
      headers: { Authorization: `Bearer ${token}` },
    })
  }
})
