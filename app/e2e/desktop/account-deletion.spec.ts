import { expect, test } from '@playwright/test'

test.use({ storageState: { cookies: [], origins: [] }, viewport: { width: 1280, height: 900 } })

test('注册建书后可以注销，并在冷静期用正确密码撤销注销、恢复书架', async ({ page }) => {
  const suffix = Date.now()
  const email = `delete-${suffix}@echobook.local`
  const password = 'delete-pass-1234'
  const bookTitle = `注销恢复验收-${suffix}`

  await page.goto('/#/login')
  await page.getByRole('button', { name: '注册' }).click()
  await page.getByLabel('怎么称呼你').fill('注销验收用户')
  await page.getByLabel('邮箱').fill(email)
  await page.getByLabel('密码').fill(password)
  await page.getByRole('button', { name: '注册并开始' }).click()
  await expect(page).toHaveURL(/#\/$/)

  await page.getByTestId('new-book-title').fill(bookTitle)
  await page.getByTestId('create-book').click()
  await expect(page).toHaveURL(/#\/books\/[^/]+$/)
  const bookUrl = page.url()

  await page.getByTestId('open-delete-account').click()
  const dialog = page.getByRole('dialog', { name: '注销账号' })
  await expect(dialog).toBeVisible()
  await expect(dialog).toContainText('永久删除')
  await page.getByTestId('delete-account-password').fill(password)
  await page.getByTestId('confirm-delete-account').click()

  await expect(page).toHaveURL(/#\/login$/)
  expect(await page.evaluate(() => localStorage.getItem('echobook.token'))).toBeNull()

  await page.getByLabel('邮箱').fill(email)
  await page.getByLabel('密码').fill(password)
  await page.getByTestId('auth-submit').click()

  await expect(page).toHaveURL(/#\/login$/)
  await expect(page.getByTestId('pending-deletion-notice')).toBeVisible()
  await expect(page.getByRole('heading', { name: '这个账号正在注销冷静期' })).toBeVisible()
  expect(await page.evaluate(() => localStorage.getItem('echobook.token'))).toBeNull()

  await page.getByTestId('auth-submit').click()

  await expect(page).toHaveURL(/#\/$/)
  await expect(page.getByText('注销验收用户')).toBeVisible()
  await expect(page.getByTestId('book-card').filter({ hasText: bookTitle })).toBeVisible()
  expect(await page.evaluate(() => localStorage.getItem('echobook.token'))).toBeTruthy()

  await page.getByTestId('book-card').filter({ hasText: bookTitle }).click()
  await expect(page).toHaveURL(bookUrl)
  await expect(page.getByText(bookTitle).first()).toBeVisible()
})
