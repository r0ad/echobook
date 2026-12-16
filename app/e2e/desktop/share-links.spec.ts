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
  const body = await response.json()
  return body.data as Session
}

async function postJson<T>(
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

test('成稿只读分享：匿名可读、撤销后立即失效', async ({ page, request, browser }) => {
  const session = await login(request)
  const bookTitle = `只读分享验收-${Date.now()}`
  const book = await postJson<{ id: string }>(request, session.token, '/books', {
    title: bookTitle,
    subtitle: '口述回忆录',
  })
  const story = await postJson<{ id: string }>(request, session.token, `/books/${book.id}/stories`, {
    content: '每到夏天，我总会想起老屋门前的那条小河。奶奶在河边洗衣，我在旁边捉鱼。',
  })
  const first = await postJson<{ id: string }>(
    request,
    session.token,
    `/stories/${story.id}:generate-draft`,
  )
  const revised = await postJson<{ id: string }>(
    request,
    session.token,
    `/books/${book.id}/drafts/${first.id}:revise`,
    {
      baseVersion: 1,
      title: '奶奶的河岸夏天',
      paragraphs: [
        {
          text: '每到夏天，老屋门前的那条小河就会浮现在我眼前。',
          sourceQuote: '我总会想起老屋门前的那条小河',
        },
      ],
    },
  )
  expect(revised.id).toBeTruthy()

  await page.addInitScript(
    ([token, user]) => {
      localStorage.setItem('echobook.token', token)
      localStorage.setItem('echobook.user', JSON.stringify(user))
    },
    [session.token, session.user] as const,
  )
  await page.goto(`/#/books/${book.id}/draft?storyId=${story.id}`)
  await expect(page.getByTestId('draft-title')).toHaveText('奶奶的河岸夏天')

  await page.getByTestId('share-draft').click()
  const result = page.getByTestId('share-link-result')
  await expect(result).toBeVisible()
  await expect(result).toContainText('无需登录即可查看')
  const shareUrl = await result.locator('a').getAttribute('href')
  expect(shareUrl).toBeTruthy()
  const token = new URL(shareUrl!).pathname.split('/').pop()
  expect(token).toMatch(/^[A-Za-z0-9_-]{16,}$/)

  const list = page.getByTestId('share-link-list')
  await expect(list).toContainText('奶奶的河岸夏天')
  await expect(list).toContainText('有效')
  expect(await list.innerText()).not.toContain(token!)

  const readerContext = await browser.newContext()
  const reader = await readerContext.newPage()
  try {
    const response = await reader.goto(shareUrl!, { waitUntil: 'domcontentloaded' })
    expect(response?.status()).toBe(200)
    expect(response?.headers()['content-type']).toContain('text/html')
    await expect(reader).toHaveTitle(`${bookTitle} · 只读分享`)
    await expect(reader.locator('h1')).toHaveText(bookTitle)
    await expect(reader.locator('h2')).toHaveText('奶奶的河岸夏天')
    await expect(reader.locator('article p')).toHaveText([
      '每到夏天，老屋门前的那条小河就会浮现在我眼前。[待确认]',
    ])
    expect(await reader.evaluate(() => localStorage.length)).toBe(0)

    page.once('dialog', (dialog) => dialog.accept())
    await page.getByTestId('revoke-share-link').click()
    await expect(result).toHaveCount(0)
    await expect(list).toContainText('已撤销')
    await expect(list.getByRole('button', { name: '撤销', exact: true })).toHaveCount(0)

    const denied = await reader.reload({ waitUntil: 'domcontentloaded' })
    expect(denied?.status()).toBe(404)
    await expect(reader.locator('h1')).toHaveText('这份分享已失效')
    await expect(reader.locator('body')).not.toContainText('奶奶的河岸夏天')
  } finally {
    await readerContext.close()
  }
})
