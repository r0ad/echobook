import { expect, test } from '@playwright/test'

test('mobile: bottom navigation and minimal flow', async ({ page }) => {
  await page.goto('/')
  await expect(page.locator('.mobile-tabbar')).toBeVisible()
  await expect(page.locator('.nav')).toBeHidden()
  await expect(page.locator('.mobile-tabbar .van-tabbar-item--active')).toHaveCount(1)
  await expect(page.locator('.mobile-tabbar .van-tabbar-item--active')).toContainText('书架')

  await page.getByTestId('new-book-title').fill('手机上的书')
  await page.getByTestId('create-book').click()
  await expect(page.locator('.mobile-tabbar')).toBeVisible()

  await page
    .getByTestId('story-input')
    .fill('小时候，我跟着父亲去城南电影院看电影，那天下着小雨，我们走回村里时鞋都湿透了。')
  await page.getByTestId('save-story').click()
  await expect(page.getByTestId('story-total')).toContainText('1')

  await page.locator('.mobile-tabbar').getByText('目录').click()
  await expect(page).toHaveURL(/\/outline$/)
  await page.getByTestId('generate-outline').click()
  await expect(page.getByTestId('chapter-item').first()).toBeVisible()
})
