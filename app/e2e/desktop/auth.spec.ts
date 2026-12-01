import { expect, test } from '@playwright/test'

test.use({ storageState: { cookies: [], origins: [] } })

test('未登录被送回登录页，注册后可进入书架并退出', async ({ page }) => {
  await page.goto('/')

  await expect(page).toHaveURL(/#\/login/)
  await expect(page.getByRole('heading', { name: '回声册' })).toBeVisible()

  await page.getByRole('button', { name: '注册' }).click()
  const email = `e2e-${Date.now()}@echobook.local`
  await page.getByLabel('怎么称呼你').fill('端到端测试')
  await page.getByLabel('邮箱').fill(email)
  await page.getByLabel('密码').fill('test-pass-1234')
  await page.getByRole('button', { name: '注册并开始' }).click()

  await expect(page).toHaveURL(/#\/$/)
  await expect(page.getByText('端到端测试')).toBeVisible()
  await expect(page.getByText('还没有书。上面写个名字，就可以开始。')).toBeVisible()

  await page.getByRole('button', { name: '退出' }).click()
  await expect(page).toHaveURL(/#\/login/)
  await expect(page.locator('.auth-submit')).toBeVisible()
})

test('错误密码给出统一提示，不写入登录态', async ({ page }) => {
  await page.goto('/#/login')
  await page.getByLabel('邮箱').fill('demo@echobook.local')
  await page.getByLabel('密码').fill('wrong-password')
  await page.locator('.auth-submit').click()

  await expect(page.getByText(/邮箱或密码不对|登录失败/)).toBeVisible()
  await expect(page).toHaveURL(/#\/login/)
  const token = await page.evaluate(() => localStorage.getItem('echobook.token'))
  expect(token).toBeNull()
})
