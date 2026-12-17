import { expect, test, type APIRequestContext } from '@playwright/test'

const API = `${process.env.ECHOBOOK_E2E_API_URL ?? 'http://127.0.0.1:18080'}/api/v1`

async function login(request: APIRequestContext): Promise<string> {
  const response = await request.post(`${API}/auth/login`, {
    data: { email: 'demo@echobook.local', password: 'demo1234' },
  })
  expect(response.ok()).toBeTruthy()
  return (await response.json()).data.token as string
}

async function sendJson<T>(
  request: APIRequestContext,
  token: string,
  method: 'POST' | 'PUT',
  path: string,
  data: unknown = {},
): Promise<T> {
  const response = await request.fetch(`${API}${path}`, {
    method,
    headers: { Authorization: `Bearer ${token}` },
    data,
  })
  const body = await response.json().catch(() => null)
  expect(response.ok(), `${method} ${path} -> ${response.status()} ${JSON.stringify(body)}`).toBeTruthy()
  expect(body?.code).toBe('0')
  return body?.data as T
}

async function resolvePendingFacts(
  request: APIRequestContext,
  token: string,
  draftId: string,
): Promise<string> {
  const headers = { Authorization: `Bearer ${token}` }
  for (let attempt = 0; attempt < 12; attempt += 1) {
    const response = await request.get(`${API}/drafts/${draftId}/facts`, { headers })
    expect(response.ok()).toBeTruthy()
    const pending = (await response.json()).data as {
      draftId: string
      version: number
      pendingFacts: number
      facts: Array<{ id: string; resolution: string }>
    }
    if (pending.pendingFacts === 0) return draftId
    const fact = pending.facts.find((item) => item.resolution === 'PENDING')
    expect(fact).toBeTruthy()
    const resolved = await sendJson<{ id: string }>(
      request,
      token,
      'POST',
      `/drafts/${pending.draftId}:resolve-fact`,
      { factId: fact!.id, action: 'confirm', baseVersion: pending.version },
    )
    draftId = resolved.id
  }
  throw new Error('成稿仍有未核对事实')
}

test('新确认的成稿尚未入目录时仍出现在预览末尾，并提示去目录页整理', async ({
  page,
  request,
}) => {
  const token = await login(request)
  const book = await sendJson<{ id: string }>(request, token, 'POST', '/books', {
    title: `未编排预览-${Date.now()}`,
    subtitle: '口述回忆录',
  })
  const bookId = book.id
  const headers = { Authorization: `Bearer ${token}` }
  try {
    const earlyStory = await sendJson<{ id: string }>(request, token, 'POST', `/books/${bookId}/stories`, {
      content: '母亲在老家院子里种了一棵枣树，每年秋天我们一起打枣。',
    })
    await sendJson(request, token, 'PUT', `/books/${bookId}/stories/${earlyStory.id}/final`, {
      source: 'ORIGINAL',
    })
    const firstOutline = await sendJson<{ version: number }>(
      request,
      token,
      'POST',
      `/books/${bookId}/outline:generate`,
    )
    const lateStory = await sendJson<{ id: string }>(request, token, 'POST', `/books/${bookId}/stories`, {
      content: '后来我进了城，在纺织厂上班，做了十二年挡车工，带过三个徒弟。',
    })
    const draft = await sendJson<{ id: string }>(
      request,
      token,
      'POST',
      `/stories/${lateStory.id}:generate-draft`,
    )
    const checkedDraftId = await resolvePendingFacts(request, token, draft.id)
    await sendJson(request, token, 'PUT', `/books/${bookId}/stories/${lateStory.id}/final`, {
      source: 'DRAFT',
      draftId: checkedDraftId,
    })

    await page.goto(`/#/books/${bookId}/preview`)
    await page.getByTestId('render-preview').click()

    await expect(page.getByTestId('preview-pages')).toBeVisible()
    const alert = page.getByTestId('preview-unoutlined-alert')
    await expect(alert).toBeVisible()
    await expect(alert).toContainText('1 篇讲述尚未编入目录')
    await expect(alert).toContainText('最后一章「尚未编入目录」')
    const outlineLink = page.getByTestId('preview-outline-link')
    await expect(outlineLink).toHaveAttribute('href', new RegExp(`/books/${bookId}/outline$`))

    const response = await request.post(`${API}/books/${bookId}:render-preview`, { headers })
    expect(response.ok()).toBeTruthy()
    expect(response.headers()['x-preview-unoutlined-stories']).toBe('1')
    const latestOutline = await request.get(`${API}/books/${bookId}/outline`, { headers })
    expect((await latestOutline.json()).data.version).toBe(firstOutline.version)

    await outlineLink.click()
    await expect(page).toHaveURL(new RegExp(`/#/books/${bookId}/outline$`))
  } finally {
    await request.delete(`${API}/books/${bookId}`, { headers }).catch(() => {})
  }
})
