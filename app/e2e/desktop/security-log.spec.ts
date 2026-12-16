import { expect, test } from '@playwright/test'

test.use({ storageState: { cookies: [], origins: [] } })

test('登录活动可在浏览器中回看，且不展示密码、邮箱或令牌', async ({ page, request }) => {
  const email = `audit-ui-${Date.now()}@echobook.local`
  const password = 'audit-ui-pass-1234'
  const api = process.env.ECHOBOOK_E2E_API || 'http://127.0.0.1:18080'

  const registered = await request.post(`${api}/api/v1/auth/register`, {
    data: { email, password, displayName: '安全记录测试' },
  })
  expect(registered.ok(), await registered.text()).toBeTruthy()

  await page.goto('/#/login')
  await page.getByLabel('邮箱').fill(email)
  await page.getByLabel('密码').fill('wrong-password')
  await page.locator('.auth-submit').click()
  await expect(page.locator('.el-message').getByText('邮箱或密码不对')).toBeVisible()
  await expect(page).toHaveURL(/#\/login/)

  await page.getByLabel('密码').fill(password)
  await page.locator('.auth-submit').click()
  await expect(page).toHaveURL(/#\/$/)

  const token = await page.evaluate(() => localStorage.getItem('echobook.token'))
  expect(token).toBeTruthy()

  await page.getByRole('link', { name: '安全记录' }).click()
  await expect(page).toHaveURL(/#\/account\/activity/)
  await expect(page.getByRole('heading', { name: '安全记录', exact: true })).toBeVisible()

  const entries = page.getByTestId('audit-entry')
  await expect(entries).toHaveCount(2)
  await expect(entries.nth(0)).toHaveAttribute('data-action', 'auth.login_succeeded')
  await expect(entries.nth(0)).toContainText('登录成功')
  await expect(entries.nth(0)).toContainText('已通过密码验证')
  await expect(entries.nth(1)).toHaveAttribute('data-action', 'auth.login_failed')
  await expect(entries.nth(1)).toContainText('登录失败')
  await expect(entries.nth(1)).toContainText('邮箱或密码未通过验证')
  await expect(entries.nth(0).locator('time')).toHaveText(/\d{4}[/-]\d{2}[/-]\d{2}/)

  const visibleText = await page.locator('body').innerText()
  expect(visibleText).not.toContain(email)
  expect(visibleText).not.toContain(password)
  expect(visibleText).not.toContain('wrong-password')
  expect(visibleText).not.toContain(token!)

  await page.getByTestId('audit-refresh').click()
  await expect(entries).toHaveCount(2)
})
