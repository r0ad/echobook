import { expect, test } from '@playwright/test'

const API = process.env.ECHOBOOK_E2E_API || 'http://127.0.0.1:18080/api/v1'

test('作者可以把书移到回收站、恢复，再永久删除', async ({ page, request }) => {
  const login = await request.post(`${API}/auth/login`, {
    data: { email: 'demo@echobook.local', password: 'demo1234' },
  })
  expect(login.ok()).toBe(true)
  const session = (await login.json()).data as {
    token: string
    user: Record<string, unknown>
  }
  const state = {
    token: session.token,
    user: JSON.stringify(session.user),
  }
  await page.addInitScript(({ token, user }) => {
    localStorage.setItem('echobook.token', token)
    localStorage.setItem('echobook.user', user)
  }, state)

  const title = `回收站验收-${Date.now()}`
  await page.goto('/#/')
  await expect(page.getByRole('heading', { name: '书架' })).toBeVisible()
  await page.getByTestId('new-book-title').fill(title)
  await page.getByTestId('create-book').click()
  await expect(page).toHaveURL(/\/books\/[^/]+$/)
  const bookId = page.url().match(/\/books\/([^/]+)$/)![1]

  try {
    // 第一次确认：移到回收站，书从书架消失但在回收站可见。
    await page.getByTestId('trash-book').click()
    await expect(page.getByText(/30 天内可由你在书架恢复，到期后才会永久清除/)).toBeVisible()
    await page.getByRole('button', { name: '移到回收站', exact: true }).last().click()
    await expect(page).toHaveURL(/#\/$/)
    const bookCard = page.getByTestId('book-card').filter({ hasText: title })
    await expect(bookCard).toHaveCount(0)
    const trashCard = page.getByTestId('trash-card').filter({ hasText: title })
    await expect(trashCard).toBeVisible()
    await expect(page.getByTestId(`restore-book-${bookId}`)).toBeVisible()

    // 刷新后仍处于回收站，说明不是只在当前页面隐藏。
    await page.reload()
    await expect(page.getByRole('heading', { name: '书架' })).toBeVisible()
    await expect(page.getByTestId('trash-card').filter({ hasText: title })).toBeVisible()
    await expect(page.getByTestId(`restore-book-${bookId}`)).toBeVisible()

    // 恢复后回到书架，回收站不再显示。
    await page.getByTestId(`restore-book-${bookId}`).click()
    await expect(page.getByTestId('trash-card').filter({ hasText: title })).toHaveCount(0)
    await expect(page.getByTestId('book-card').filter({ hasText: title })).toBeVisible()
    await page.reload()
    await expect(page.getByTestId('book-card').filter({ hasText: title })).toBeVisible()
    await expect(page.getByTestId('trash-card').filter({ hasText: title })).toHaveCount(0)

    // 再次移到回收站，永久删除须输入书名确认，删除后列表和服务端都不可见。
    await page.getByTestId('book-card').filter({ hasText: title }).click()
    await expect(page.getByTestId('trash-book')).toBeVisible()
    await page.getByTestId('trash-book').click()
    await page.getByRole('button', { name: '移到回收站', exact: true }).last().click()
    await expect(page).toHaveURL(/#\/$/)
    await expect(page.getByTestId('trash-card').filter({ hasText: title })).toBeVisible()

    // 此时只是移入回收站，详情已经对普通入口隐藏。
    expect((await request.get(`${API}/books/${bookId}`, {
      headers: { Authorization: `Bearer ${session.token}` },
    })).status()).toBe(404)

    await page.getByTestId(`delete-book-${bookId}`).click()
    const dialog = page.locator('.el-message-box')
    await expect(dialog).toContainText('永久删除后，讲述、照片、记忆和成稿都无法恢复')
    const input = dialog.locator('input')
    await input.fill('不是书名')
    await dialog.getByRole('button', { name: '永久删除', exact: true }).click()
    await expect(dialog.getByText('书名不一致，尚未删除')).toBeVisible()
    await input.fill(title)
    await dialog.getByRole('button', { name: '永久删除', exact: true }).click()
    await expect(page.getByTestId('trash-card').filter({ hasText: title })).toHaveCount(0)
    expect((await request.get(`${API}/books/${bookId}`, {
      headers: { Authorization: `Bearer ${session.token}` },
    })).status()).toBe(404)
  } finally {
    // 无论断言在哪一步失败，都清理本次创建的书，避免演示数据累积。
    await request.delete(`${API}/books/${bookId}`, {
      headers: { Authorization: `Bearer ${session.token}` },
    })
  }
})
