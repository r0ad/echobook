import { expect, test, type Page } from '@playwright/test'
import { readFile } from 'node:fs/promises'
import path from 'node:path'

const storyText =
  '小时候最难忘的事，是跟着父亲去城南电影院。那天下了小雨，父亲把外套披在我身上，自己只穿一件旧衬衫。'

async function downloadAndCheckPdf(page: Page): Promise<Buffer> {
  const downloadPromise = page.waitForEvent('download')
  await page.getByTestId('download-pdf').click()
  const download = await downloadPromise
  expect(download.suggestedFilename()).toBe('preview.pdf')
  const saved = await download.path()
  expect(saved).toBeTruthy()
  const bytes = await readFile(saved as string)
  expect(bytes.subarray(0, 5).toString('latin1')).toBe('%PDF-')
  expect(bytes.length).toBeGreaterThan(1000)
  return bytes
}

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
  await expect
    .poll(() =>
      page
        .getByTestId('asset-thumb')
        .first()
        .evaluate((node) => {
          const image = node as HTMLImageElement
          return image.complete && image.naturalWidth > 0
        }),
    )
    .toBe(true)
  await expect(page.getByTestId('photo-error')).toHaveCount(0)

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

  // 6. 成稿：逐段出处 → 编辑保存 v2（保留 v1）→ 核对确认 v2 入书
  await page.getByRole('link', { name: '成稿' }).click()
  await page.getByTestId('generate-draft').click()
  await expect(page.getByTestId('draft-paragraph').first()).toBeVisible()
  await expect(page.getByTestId('draft-quote').first()).toContainText('出处')
  await expect(page.getByTestId('draft-version')).toHaveCount(1)
  const originalTitle = await page.getByTestId('draft-title').innerText()

  await page.getByTestId('edit-draft').click()
  const editTitle = page.getByTestId('draft-edit-title')
  await expect(editTitle).toBeVisible()
  await editTitle.fill('城南电影院的那场雨')
  await page
    .getByTestId('draft-edit-text')
    .first()
    .fill('那场雨下得不大，父亲把外套披在我身上，自己只穿一件旧衬衫。')
  await page.getByTestId('draft-edit-quote').first().fill('父亲把外套披在我身上')
  await page.getByTestId('save-draft-revision').click()

  await expect(editTitle).toHaveCount(0)
  await expect(page.getByTestId('draft-title')).toHaveText('城南电影院的那场雨')
  await expect(page.getByTestId('draft-version')).toHaveCount(2)
  await expect(page.getByTestId('draft-not-selected-hint')).toContainText('尚未入书')

  // 旧版 v1 仍可查且只读；新版有待核对段落，勾选核对后才允许确认。
  await page.getByTestId('draft-version').filter({ hasText: /^v1/ }).click()
  await expect(page.getByTestId('draft-title')).toHaveText(originalTitle)
  await expect(page.getByTestId('edit-draft')).toBeDisabled()
  await page.getByTestId('draft-version').filter({ hasText: /^v2/ }).click()
  await expect(page.getByTestId('draft-title')).toHaveText('城南电影院的那场雨')
  const ack = page.getByTestId('ack-pending-confirmations')
  await expect(ack).toBeVisible()
  await ack.check()
  await page.getByTestId('confirm-draft').click()
  await expect(page.getByTestId('draft-confirmed-badge')).toContainText('当前已确认入书')
  await page.getByRole('tab', { name: '已确认入书' }).click()
  await expect(page.getByTestId('confirmed-draft-panel')).toContainText('v2')
  await expect(page.getByTestId('confirmed-draft-panel')).toContainText('城南电影院的那场雨')

  // 7. 目录
  await page.getByRole('link', { name: '目录' }).click()
  await page.getByTestId('generate-outline').click()
  await expect(page.getByTestId('chapter-item').first()).toBeVisible()
  await expect(page.getByTestId('gap-count')).toBeVisible()

  // 8. 校对预览按已确认成稿生成并下载 PDF
  await page.getByRole('link', { name: '预览' }).click()
  await expect(page.getByTestId('final-source-summary')).toBeVisible()
  await expect(page.getByTestId('final-count-draft')).toContainText('已确认成稿 1 篇')
  await expect(page.getByTestId('final-count-original')).toContainText('使用讲述原话 0 篇')
  await expect(page.getByTestId('final-count-unconfirmed')).toContainText('尚未确认，暂按原话 0 篇')
  await page.getByTestId('render-preview').click()
  await expect(page.getByTestId('preview-pages')).toContainText(/共 \d+ 页/)
  await expect(page.getByTestId('download-pdf')).toBeVisible()
  await downloadAndCheckPdf(page)

  // 9. 改选讲述原话：预览来源计数恢复为原话，并重新生成、下载 PDF
  await page.getByRole('link', { name: '成稿' }).click()
  await page.getByRole('tab', { name: '已确认使用原话' }).click()
  await expect(page.getByTestId('original-unconfirmed-badge')).toBeVisible()
  await page.getByTestId('confirm-original').click()
  await expect(page.getByTestId('original-confirmed-badge')).toContainText('当前已确认使用原话')

  await page.getByRole('link', { name: '预览' }).click()
  await expect(page.getByTestId('final-source-summary')).toBeVisible()
  await expect(page.getByTestId('final-count-draft')).toContainText('已确认成稿 0 篇')
  await expect(page.getByTestId('final-count-original')).toContainText('使用讲述原话 1 篇')
  await expect(page.getByTestId('final-count-unconfirmed')).toContainText('尚未确认，暂按原话 0 篇')
  await page.getByTestId('render-preview').click()
  await expect(page.getByTestId('preview-pages')).toContainText(/共 \d+ 页/)
  await expect(page.getByTestId('download-pdf')).toBeVisible()
  await downloadAndCheckPdf(page)
})
