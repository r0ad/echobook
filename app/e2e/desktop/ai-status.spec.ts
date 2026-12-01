import { expect, test } from '@playwright/test'

test('会话页显示 AI 状态：未配置 key 时明确本地回复', async ({ page }) => {
  await page.goto('/')
  await page.getByTestId('new-book-title').fill('AI 状态')
  await page.getByTestId('create-book').click()
  await expect(page).toHaveURL(/\/books\/[^/]+$/)

  await page.getByRole('link', { name: '会话' }).click()
  await expect(page.getByTestId('message-list')).toBeVisible()

  const chip = page.locator('.ai-status')
  await expect(chip).toBeVisible()
  await expect(chip).toContainText('本地回复')
})
