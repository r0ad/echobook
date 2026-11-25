import { expect, test } from '@playwright/test'
import { readFile } from 'node:fs/promises'
import path from 'node:path'

const storyText =
  '小时候最难忘的事，是跟着父亲去城南电影院。那天下了小雨，父亲把外套披在我身上，自己只穿一件旧衬衫。'

test('从界面走通：建书→讲述+照片→会话→记忆→成稿→目录→PDF', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByRole('heading', { name: '书架' })).toBeVisible()

  // 1. 建书
  await page.getByTestId('new-book-title').fill('我的一生')
  await page.getByTestId('create-book').click()
  await expect(page).toHaveURL(/\/books\/[^/]+$/)
  await expect(page.getByRole('heading', { name: '我的一生' })).toBeVisible()

  // 2. 写一段讲述
  await page.getByTestId('story-input').fill(storyText)
  await expect(page.getByTestId('story-count')).toContainText('字')
  await page.getByTestId('save-story').click()
  await expect(page.getByTestId('story-item').first()).toContainText('城南电影院')
  await expect(page.getByTestId('story-total')).toContainText('1')

  // 3. 上传照片
  const photo = path.join(process.cwd(), 'e2e', 'fixtures', 'photo.png')
  await page.getByTestId('photo-input').setInputFiles(photo)
  await expect(page.getByTestId('asset-thumb').first()).toBeVisible()

  // 4. 会话追问（SSE 回放）
  await page.getByRole('link', { name: '会话' }).click()
  await expect(page.getByTestId('message-list')).toBeVisible()
  await page.getByTestId('chat-input').fill('那后来呢？父亲说了什么？')
  await page.getByTestId('send-message').click()
  await expect(page.getByTestId('message-user').last()).toContainText('后来呢')
  await expect(page.getByTestId('message-assistant').last()).not.toBeEmpty({ timeout: 30_000 })
  const reply = await page.getByTestId('message-assistant').last().innerText()
  expect(reply.trim().length).toBeGreaterThan(4)

  // 5. 记忆：抽取并确认
  await page.getByRole('link', { name: '记忆' }).click()
  await page.getByTestId('extract-memory').first().click()
  await expect(page.getByTestId('memory-item').first()).toBeVisible()
  const memoryText = await page.getByTestId('memory-item').first().innerText()
  expect(memoryText).toContain('原话')
  await page.getByTestId('confirm-memory').first().click()
  await page.getByRole('tab', { name: '已确认' }).click()
  await expect(page.getByTestId('memory-item').first()).toBeVisible()

  // 6. 成稿：逐段出处
  await page.getByRole('link', { name: '成稿' }).click()
  await page.getByTestId('generate-draft').click()
  await expect(page.getByTestId('draft-paragraph').first()).toBeVisible()
  await expect(page.getByTestId('draft-quote').first()).toContainText('出处')

  // 7. 目录
  await page.getByRole('link', { name: '目录' }).click()
  await page.getByTestId('generate-outline').click()
  await expect(page.getByTestId('chapter-item').first()).toBeVisible()
  await expect(page.getByTestId('gap-count')).toBeVisible()

  // 8. PDF 预览与下载
  await page.getByRole('link', { name: '预览' }).click()
  await page.getByTestId('render-preview').click()
  await expect(page.getByTestId('preview-pages')).toContainText(/共 \d+ 页/)

  const downloadPromise = page.waitForEvent('download')
  await page.getByTestId('download-pdf').click()
  const download = await downloadPromise
  expect(download.suggestedFilename()).toBe('preview.pdf')
  const saved = await download.path()
  expect(saved).toBeTruthy()
  const bytes = await readFile(saved as string)
  expect(bytes.subarray(0, 5).toString('latin1')).toBe('%PDF-')
})
