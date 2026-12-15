import { expect, test } from '@playwright/test'

test('mobile: bottom navigation and minimal flow', async ({ page }) => {
  const errors: string[] = []
  page.on('pageerror', (error) => errors.push(error.message))
  page.on('console', (message) => {
    // 目录尚未生成时，目录页加载会收到预期的 404；这类资源加载日志不属于脚本异常。
    if (message.type() === 'error' && !message.text().includes('Failed to load resource')) {
      errors.push(message.text())
    }
  })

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

  const bookId = new URL(page.url()).hash.split('/')[2]
  expect(bookId).toBeTruthy()

  // 移动端窄屏可达：成稿页可生成与进入编辑，取消后回到只读展示。
  await page.goto(`/#/books/${bookId}/draft`)
  await expect(page.getByTestId('generate-draft')).toBeVisible()
  await page.getByTestId('generate-draft').click()
  await expect(page.getByTestId('draft-paragraph').first()).toBeVisible()
  await page.getByTestId('edit-draft').click()
  await expect(page.getByTestId('draft-edit-title')).toBeVisible()
  await page.getByTestId('cancel-draft-edit').click()
  await expect(page.getByTestId('edit-draft')).toBeVisible()
  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBeLessThanOrEqual(1)

  // 移动端窄屏可达：预览页显示最终稿来源汇总，未确认讲述按原话生成 PDF。
  await page.goto(`/#/books/${bookId}/preview`)
  await expect(page.getByTestId('final-source-summary')).toBeVisible()
  await expect(page.getByTestId('final-count-unconfirmed')).toContainText('尚未确认，暂按原话 1 篇')
  await page.getByTestId('render-preview').click()
  await expect(page.getByTestId('preview-pages')).toContainText(/共 \d+ 页/)
  await expect(page.getByTestId('download-pdf')).toBeVisible()
  await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)).toBeLessThanOrEqual(1)
  expect(errors).toEqual([])
})
