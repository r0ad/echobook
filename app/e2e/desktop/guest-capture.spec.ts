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

  const invalidVisitor = await browser.newContext()
  const invalidPage = await invalidVisitor.newPage()
  await invalidPage.goto('/#/capture/not-a-real-invite')
  await expect(invalidPage.getByTestId('invite-unavailable')).toContainText('讲述邀请不存在或已失效')
  await expect(invalidPage.getByTestId('guest-story-input')).toHaveCount(0)
  await invalidVisitor.close()
  await visitor.close()
})
