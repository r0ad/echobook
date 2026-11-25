import { expect, test } from '@playwright/test'

const ABS = 'http://127.0.0.1:18080'

test('服务器对话框：测试连接、保存绝对地址后跨域建书，并持久化', async ({ page }) => {
  await page.goto('/')
  await page.evaluate(() => localStorage.removeItem('echobook.apiBaseUrl'))
  await page.reload()
  await expect(page.getByRole('heading', { name: '书架' })).toBeVisible()

  await page.getByRole('button', { name: '服务器' }).click()
  const dialog = page.getByRole('dialog', { name: '后端地址' })
  await expect(dialog).toBeVisible()

  await dialog.getByPlaceholder('http://127.0.0.1:18080').fill(ABS)
  await dialog.getByRole('button', { name: '测试连接' }).click()
  await expect(dialog.getByText(/连接成功 · 回声册/)).toBeVisible()

  await dialog.getByRole('button', { name: '保存' }).click()
  await expect(dialog).toBeHidden()
  expect(await page.evaluate(() => localStorage.getItem('echobook.apiBaseUrl'))).toBe(ABS)

  const title = `跨域验收-${Date.now()}`
  await page.getByTestId('new-book-title').fill(title)
  await page.getByTestId('create-book').click()
  await expect(page).toHaveURL(/\/books\/[^/]+$/)

  await page.goto('/')
  await expect(page.getByTestId('book-list')).toContainText(title)
  expect(await page.evaluate(() => localStorage.getItem('echobook.apiBaseUrl'))).toBe(ABS)
})

test('服务器对话框：非法地址被拒且不覆盖已保存地址', async ({ page }) => {
  await page.goto('/')
  await page.evaluate((value) => localStorage.setItem('echobook.apiBaseUrl', value), ABS)
  await page.reload()
  await expect(page.getByRole('heading', { name: '书架' })).toBeVisible()

  await page.getByRole('button', { name: '服务器' }).click()
  const dialog = page.getByRole('dialog', { name: '后端地址' })
  await dialog.getByPlaceholder('http://127.0.0.1:18080').fill('ftp://example.com')
  await dialog.getByRole('button', { name: '保存' }).click()
  await expect(page.getByText(/地址需要以 http:\/\/ 或 https:\/\/ 开头/)).toBeVisible()
  expect(await page.evaluate(() => localStorage.getItem('echobook.apiBaseUrl'))).toBe(ABS)
})
