import { expect, test, type APIRequestContext } from '@playwright/test'

const API = process.env.ECHOBOOK_E2E_API || 'http://127.0.0.1:18080/api/v1'

interface Session {
  token: string
  user: { id: string; email: string; displayName: string }
}

async function login(request: APIRequestContext): Promise<Session> {
  const response = await request.post(`${API}/auth/login`, {
    data: { email: 'demo@echobook.local', password: 'demo1234' },
  })
  expect(response.ok()).toBeTruthy()
  return (await response.json()).data as Session
}

async function post<T>(
  request: APIRequestContext,
  token: string,
  path: string,
  data: unknown = {},
): Promise<T> {
  const response = await request.post(`${API}${path}`, {
    headers: { Authorization: `Bearer ${token}` },
    data,
  })
  const body = await response.json().catch(() => null)
  expect(response.ok(), `POST ${path} -> ${response.status()} ${JSON.stringify(body)}`).toBeTruthy()
  expect(body?.code).toBe('0')
  return body?.data as T
}

test('会话页把用户原话一键收进书中，保存为可继续编辑的草稿', async ({ page, request }) => {
  const session = await login(request)
  const book = await post<{ id: string }>(request, session.token, '/books', {
    title: `会话入库验收-${Date.now()}`,
  })
  const conversation = await post<{ id: string }>(
    request,
    session.token,
    `/books/${book.id}/conversations`,
  )
  const firstWords = '我小时候住在城南的老院子里，院门口有一棵很高的槐树。'
  const secondWords = '每年槐花开的时候，母亲都会把花摘下来做槐花饭。'
  await post(request, session.token, `/conversations/${conversation.id}/messages`, { content: firstWords })
  await post(request, session.token, `/conversations/${conversation.id}/messages`, { content: secondWords })

  await page.addInitScript(
    ([token, user, key, conversationId]) => {
      localStorage.setItem('echobook.token', token)
      localStorage.setItem('echobook.user', JSON.stringify(user))
      sessionStorage.setItem(key, conversationId)
    },
    [session.token, session.user, `echobook.conversation.${book.id}`, conversation.id] as const,
  )
  await page.goto(`/#/books/${book.id}/conversation`)
  const userMessages = page.getByTestId('message-user')
  await expect(userMessages).toHaveCount(2)
  await expect(userMessages.nth(0)).toContainText(firstWords)
  await expect(userMessages.nth(1)).toContainText(secondWords)
  await expect(page.getByTestId('conversation-import-hint')).toContainText(
    `${(firstWords + '\n\n' + secondWords).length} 字`,
  )

  await page.getByTestId('import-conversation').click()
  await expect(page.getByTestId('conversation-import-success')).toContainText('已把')
  await expect(page.getByTestId('conversation-import-success')).toContainText('保存为 1 段草稿')
  await expect(page.getByRole('button', { name: '去成稿看看' })).toBeVisible()

  const storiesResponse = await request.get(`${API}/books/${book.id}/stories`, {
    headers: { Authorization: `Bearer ${session.token}` },
  })
  expect(storiesResponse.ok()).toBeTruthy()
  const stories = (await storiesResponse.json()).data as Array<{ content: string; status: string }>
  expect(stories).toHaveLength(1)
  expect(stories[0].status).toBe('draft')
  expect(stories[0].content).toBe(`${firstWords}\n\n${secondWords}`)

  // 重复点击不会重复收进同一批草稿。
  await page.getByTestId('import-conversation').click()
  await expect(page.getByTestId('conversation-import-success')).toBeVisible()
  const afterRetry = await request.get(`${API}/books/${book.id}/stories`, {
    headers: { Authorization: `Bearer ${session.token}` },
  })
  expect((await afterRetry.json()).data).toHaveLength(1)
})
