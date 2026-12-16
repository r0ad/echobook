import { expect, test } from '@playwright/test'

type ApiBody<T> = { code: string; data: T }
type ExtractedMemory = { id: string; type: string; value: string; normalizedValue?: string }
type ConflictGroup = { type: string; normalizedValue: string; memories: ExtractedMemory[] }

/**
 * 记忆冲突的人工裁决闭环：两段讲述给出不同的父亲姓名，
 * 页面展示冲突与原话，用户保留其中一条后另一条自动忽略。
 */
test('memory conflict can be reviewed and resolved in the browser', async ({ page }) => {
  await page.goto('/')
  const login = await page.request.post('/api/v1/auth/login', {
    data: { email: 'demo@echobook.local', password: 'demo1234' },
  })
  expect(login.ok()).toBeTruthy()
  const session = (await login.json() as ApiBody<{ token: string; user: { email: string; displayName: string } }>).data
  const headers = { Authorization: `Bearer ${session.token}` }

  const createBook = await page.request.post('/api/v1/books', {
    headers,
    data: { title: `父亲姓名冲突-${Date.now()}` },
  })
  expect(createBook.status()).toBe(201)
  const bookId = (await createBook.json() as ApiBody<{ id: string }>).data.id

  try {
    const stories = [
      '我的父亲叫张伟，他是个温和的人，总爱笑。',
      '我的父亲叫李明，他每天清早都去附近的公园散步，身体一直很好。',
    ]
    const extracted: ExtractedMemory[] = []
    for (const content of stories) {
      const createStory = await page.request.post(`/api/v1/books/${bookId}/stories`, {
        headers,
        data: { content, status: 'done' },
      })
      expect(createStory.status()).toBe(201)
      const storyId = (await createStory.json() as ApiBody<{ id: string }>).data.id
      const result = await page.request.post(`/api/v1/stories/${storyId}:extract-memories`, { headers })
      expect(result.status()).toBe(200)
      extracted.push(...(await result.json() as ApiBody<ExtractedMemory[]>).data)
    }
    const candidates = extracted.filter((memory) => memory.value === '张伟' || memory.value === '李明')
    expect(candidates.map((memory) => memory.value).sort()).toEqual(['张伟', '李明'])
    const chosen = candidates.find((memory) => memory.value === '李明')!
    const ignored = candidates.find((memory) => memory.value === '张伟')!

    await page.evaluate(
      ([token, user]) => {
        localStorage.setItem('echobook.token', token)
        localStorage.setItem('echobook.user', user)
      },
      [session.token, JSON.stringify(session.user)] as const,
    )
    await page.reload()
    await page.goto(`/#/books/${bookId}/memory`)

    const conflictCard = page.getByTestId('memory-conflicts')
    await expect(conflictCard).toBeVisible()
    await expect(conflictCard).toContainText('父亲')
    await expect(conflictCard).toContainText('张伟')
    await expect(conflictCard).toContainText('李明')
    await expect(conflictCard).toContainText('我的父亲叫张伟')

    await page.getByTestId(`resolve-conflict-${chosen.id}`).click()
    await expect(page.getByTestId('memory-conflicts')).toHaveCount(0)

    const groupsResponse = await page.request.get(`/api/v1/books/${bookId}/memory-conflicts`, { headers })
    expect(groupsResponse.status()).toBe(200)
    expect((await groupsResponse.json() as ApiBody<ConflictGroup[]>).data).toHaveLength(0)

    const confirmedResponse = await page.request.get(`/api/v1/books/${bookId}/memories?status=confirmed`, { headers })
    const confirmed = (await confirmedResponse.json() as ApiBody<ExtractedMemory[]>).data
    expect(confirmed.map((memory) => memory.value)).toContain('李明')
    expect(confirmed.map((memory) => memory.value)).not.toContain('张伟')

    const dismissedResponse = await page.request.get(`/api/v1/books/${bookId}/memories?status=dismissed`, { headers })
    const dismissed = (await dismissedResponse.json() as ApiBody<ExtractedMemory[]>).data
    expect(dismissed.map((memory) => memory.id)).toContain(ignored.id)
  } finally {
    await page.request.delete(`/api/v1/books/${bookId}`, { headers })
  }
})
