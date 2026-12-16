import { expect, test } from '@playwright/test'

test.use({ storageState: { cookies: [], origins: [] } })

test('所有者生成邀请，长辈无需登录即可讲述，书内可见且失效链接不能写', async ({ page, browser }) => {
  const stamp = Date.now()
  const title = `外公的船坞 ${stamp}`
  const registration = await page.request.post('/api/v1/auth/register', {
    data: {
      email: `guest-owner-${stamp}@example.com`,
      password: 'test-pass-1234',
      displayName: '组织者',
    },
  })
  expect(registration.status()).toBe(201)
  const session = (await registration.json()).data
  const createdBook = await page.request.post('/api/v1/books', {
    headers: { Authorization: `Bearer ${session.token}` },
    data: { title },
  })
  expect(createdBook.status()).toBe(201)
  const bookId = (await createdBook.json()).data.id

  await page.goto('/')
  await page.evaluate(
    ([token, user]) => {
      localStorage.setItem('echobook.token', token)
      localStorage.setItem('echobook.user', JSON.stringify(user))
    },
    [session.token, session.user] as const,
  )
  await page.reload()
  await page.goto(`/#/books/${bookId}`)
  await expect(page.getByTestId('capture-invite-card')).toBeVisible()
  await page.getByTestId('create-capture-invite').click()
  const link = await page.getByTestId('capture-invite-link').inputValue()
  expect(link).toMatch(/#\/capture\/[A-Za-z0-9_-]{43}$/)
  await page.context().grantPermissions(['clipboard-read', 'clipboard-write'])
  await page.getByTestId('copy-capture-invite').click()
  await expect(page.getByTestId('capture-invite-copy-hint')).toContainText('链接已复制')
  expect(await page.evaluate(() => navigator.clipboard.readText())).toBe(link)
  const ownerHeaders = { Authorization: `Bearer ${session.token}` }
  const firstList = await page.request.get(`/api/v1/books/${bookId}/capture-invites`, { headers: ownerHeaders })
  expect(firstList.status()).toBe(200)
  const firstActive = (await firstList.json()).data.items
  expect(firstActive).toHaveLength(1)
  expect(firstActive[0].id).toBeTruthy()
  await expect(page.locator('[data-testid^="active-capture-invite-"]')).toHaveCount(1)

  await page.getByTestId('create-capture-invite').click()
  await expect(page.getByTestId('capture-invite-link')).not.toHaveValue(link)
  const secondLink = await page.getByTestId('capture-invite-link').inputValue()
  expect(secondLink).toMatch(/#\/capture\/[A-Za-z0-9_-]{43}$/)
  expect(secondLink).not.toBe(link)
  await expect(page.locator('[data-testid^="active-capture-invite-"]')).toHaveCount(2)
  const secondList = await page.request.get(`/api/v1/books/${bookId}/capture-invites`, { headers: ownerHeaders })
  const secondActive = (await secondList.json()).data.items
  expect(secondActive).toHaveLength(2)
  expect(Object.keys(secondActive[0]).sort()).toEqual(['createdAt', 'expiresAt', 'id'])
  const revokedId = secondActive[0].id
  expect(new Set(secondActive.map((invite: { id: string }) => invite.id)).size).toBe(2)

  let confirmation = ''
  page.once('dialog', async (dialog) => {
    confirmation = dialog.message()
    await dialog.accept()
  })
  await page.getByTestId(`revoke-capture-invite-${revokedId}`).click()
  await expect(page.locator('[data-testid^="active-capture-invite-"]')).toHaveCount(1)
  await expect(page.getByTestId('capture-invite-link')).toHaveCount(0)
  expect(confirmation).toContain('已经收到的讲述不会删除')
  const revokedToken = new URL(secondLink).hash.replace('#/capture/', '')
  const revokedSubmit = await page.request.post(`/api/v1/public/capture-invites/${revokedToken}/stories`, {
    data: { content: '这条邀请已经撤销，访客不应该还能通过旧页面提交这段讲述。' },
  })
  expect(revokedSubmit.status()).toBe(404)
  const afterRevoke = await page.request.get(`/api/v1/books/${bookId}/capture-invites`, { headers: ownerHeaders })
  expect((await afterRevoke.json()).data.items.map((invite: { id: string }) => invite.id)).toEqual([firstActive[0].id])

  const revokedVisitor = await browser.newContext()
  const revokedPage = await revokedVisitor.newPage()
  await revokedPage.goto(secondLink)
  await expect(revokedPage.getByTestId('invite-unavailable')).toContainText('讲述邀请不存在或已失效')
  await expect(revokedPage.getByTestId('guest-story-input')).toHaveCount(0)
  await revokedVisitor.close()

  const visitor = await browser.newContext()
  const visitorPage = await visitor.newPage()
  await visitorPage.goto(link)
  expect(await visitorPage.evaluate(() => localStorage.getItem('echobook.token'))).toBeNull()
  await expect(visitorPage.getByTestId('invite-book-title')).toHaveText(title)
  await expect(visitorPage.getByTestId('guest-story-input')).toBeVisible()
  await expect(visitorPage.getByTestId('guest-submit')).toBeDisabled()
  const firstStory = '外公年轻时在江边修木船，总说每块木头都有自己的脾气，也从来不催别人。'
  await visitorPage.getByTestId('guest-story-input').fill(firstStory)
  await expect(visitorPage.getByTestId('guest-submit')).toBeEnabled()
  await visitorPage.getByTestId('guest-submit').click()
  await expect(visitorPage.getByTestId('guest-delivered')).toContainText(`这 ${firstStory.length} 个字已经交到家人手里`)
  await expect(visitorPage.getByTestId('guest-story-input')).toHaveValue('')

  await visitorPage.getByTestId('guest-story-input').fill('后来船坞拆了，他还常去江边坐一会儿，听水拍岸的声音。')
  await visitorPage.getByTestId('guest-submit').click()
  await expect(visitorPage.getByTestId('guest-delivered')).toBeVisible()

  await page.reload()
  await expect(page.getByTestId('story-item').filter({ hasText: firstStory })).toBeVisible()
  await expect(page.getByTestId('story-total')).toHaveText('2 段')
  await expect(page.locator('[data-testid^="active-capture-invite-"]')).toHaveCount(1)
  await expect(page.getByTestId(`active-capture-invite-${firstActive[0].id}`)).toBeVisible()
  await expect(page.getByTestId(`active-capture-invite-${revokedId}`)).toHaveCount(0)

  const invalidVisitor = await browser.newContext()
  const invalidPage = await invalidVisitor.newPage()
  await invalidPage.goto('/#/capture/not-a-real-invite')
  await expect(invalidPage.getByTestId('invite-unavailable')).toContainText('讲述邀请不存在或已失效')
  await expect(invalidPage.getByTestId('guest-story-input')).toHaveCount(0)
  await invalidVisitor.close()
  await visitor.close()
})
