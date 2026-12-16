import { expect, test, type APIRequestContext, type Browser, type BrowserContext, type Page } from '@playwright/test'
import path from 'node:path'

const API = process.env.ECHOBOOK_E2E_API || 'http://127.0.0.1:18084/api/v1'
const PASSWORD = 'Role-e2e-1234'
const PHOTO = path.join(process.cwd(), 'e2e', 'fixtures', 'photo.png')
const ROLE_LABELS = {
  COLLABORATOR: '协作者（可讲述、整理、成稿和管理内容）',
  STORYTELLER: '讲述者（可添加讲述与照片）',
  READER: '读者（只读）',
} as const

test.use({ storageState: { cookies: [], origins: [] } })

interface Account {
  id: string
  email: string
  displayName: string
  token: string
}

async function registerThroughApi(request: APIRequestContext, prefix: string): Promise<Account> {
  const suffix = `${Date.now()}-${Math.random().toString(16).slice(2, 8)}`
  const email = `${prefix}-${suffix}@example.com`
  const displayName = `${prefix}成员`
  const response = await request.post(`${API}/auth/register`, {
    data: { email, password: PASSWORD, displayName },
  })
  expect(response.status(), `注册失败：${await response.text()}`).toBe(201)
  const body = await response.json()
  expect(body.code).toBe('0')
  return { id: body.data.user.id, email, displayName, token: body.data.token }
}

async function loggedInContext(browser: Browser): Promise<{ context: BrowserContext; page: Page }> {
  const context = await browser.newContext({
    viewport: { width: 1280, height: 900 },
    storageState: { cookies: [], origins: [] },
  })
  const page = await context.newPage()
  await page.goto('/#/login')
  return { context, page }
}

async function signIn(page: Page, account: Account): Promise<void> {
  await expect(page.locator('.auth-submit')).toBeVisible()
  await page.getByLabel('邮箱').fill(account.email)
  await page.getByLabel('密码').fill(PASSWORD)
  await page.locator('.auth-submit').click()
  await expect(page).toHaveURL(/#\/$/)
  await expect(page.getByRole('heading', { name: '书架' })).toBeVisible()
}

async function chooseRole(page: Page, testId: string, role: keyof typeof ROLE_LABELS): Promise<void> {
  await page.getByTestId(testId).click()
  const option = page.locator('.el-select-dropdown__item:visible').filter({ hasText: ROLE_LABELS[role] }).first()
  await expect(option).toBeVisible()
  await option.click()
}

async function createBookInUi(page: Page, title: string): Promise<string> {
  await page.getByTestId('new-book-title').fill(title)
  await page.getByTestId('create-book').click()
  await expect(page).toHaveURL(/#\/books\/[^/]+$/)
  await expect(page.getByRole('heading', { name: title })).toBeVisible()
  const bookId = page.url().match(/#\/books\/([^/?#]+)$/)?.[1]
  expect(bookId, `地址应包含书号：${page.url()}`).toBeTruthy()
  return bookId!
}

async function inviteLinkFromMembers(page: Page, role: keyof typeof ROLE_LABELS): Promise<string> {
  await expect(page.getByTestId('create-invite')).toBeVisible()
  await chooseRole(page, 'member-new-role', role)
  await page.getByTestId('create-invite').click()
  const link = page.getByTestId('invite-link')
  await expect(link).toBeVisible()
  await expect.poll(async () => link.inputValue()).toContain('#/invite/')
  const url = await link.inputValue()
  expect(url).toMatch(/^http:\/\/127\.0\.0\.1:15177\/#\/invite\/[^/]+$/)
  return url
}

async function acceptInviteInBrowser(page: Page, inviteUrl: string, account: Account, bookId: string): Promise<void> {
  await page.goto(inviteUrl)
  await expect(page).toHaveURL(/#\/login\?next=/)
  await signInWithoutBooks(page, account)
  await expect(page).toHaveURL(new RegExp(`#/books/${bookId}$`))
}

async function signInWithoutBooks(page: Page, account: Account): Promise<void> {
  await page.getByLabel('邮箱').fill(account.email)
  await page.getByLabel('密码').fill(PASSWORD)
  await page.locator('.auth-submit').click()
}

async function memberRole(request: APIRequestContext, ownerToken: string, bookId: string, userId: string): Promise<string> {
  const response = await request.get(`${API}/books/${bookId}/members`, {
    headers: { Authorization: `Bearer ${ownerToken}` },
  })
  expect(response.ok()).toBe(true)
  const members = ((await response.json()).data as { userId: string; role: string }[])
  const member = members.find((item) => item.userId === userId)
  expect(member, '成员应出现在成员列表中').toBeTruthy()
  return member!.role
}

test('所有者邀请读者：读者能回看原故事但不能写作或管理成员；升级为协作者后可写，移出后立即失去访问', async ({ browser, request }) => {
  const owner = await registerThroughApi(request, '所有者')
  const reader = await registerThroughApi(request, '读者')
  const ownerSession = await loggedInContext(browser)
  const readerSession = await loggedInContext(browser)
  try {
    const ownerPage = ownerSession.page
    const readerPage = readerSession.page
    await signIn(ownerPage, owner)
    const title = `角色回归读者-${Date.now()}`
    const bookId = await createBookInUi(ownerPage, title)
    const originalStory = '小时候每逢端午，祖母总在灶台边包粽子。她教我先卷起粽叶，再放一把糯米和两颗红枣。'
    await ownerPage.getByTestId('story-input').fill(originalStory)
    await ownerPage.getByTestId('save-story').click()
    await expect(ownerPage.getByTestId('story-item')).toHaveCount(1)
    await expect(ownerPage.getByText('写好了，已经收进书里', { exact: true })).toBeVisible()

    await ownerPage.getByTestId('open-members').click()
    await expect(ownerPage).toHaveURL(new RegExp(`#/books/${bookId}/members$`))
    const inviteUrl = await inviteLinkFromMembers(ownerPage, 'READER')

    await acceptInviteInBrowser(readerPage, inviteUrl, reader, bookId)
    await expect(readerPage.getByRole('heading', { name: title })).toBeVisible()
    await expect(readerPage.getByTestId('story-item')).toHaveCount(1)
    await expect(readerPage.getByTestId('story-item')).toContainText(originalStory)
    expect(await memberRole(request, owner.token, bookId, reader.id)).toBe('READER')

    const blockedStory = '这是读者尝试写入的一段文字，不应该被收进这本书，也不能增加篇目数量。'
    await readerPage.getByTestId('story-input').fill(blockedStory)
    await expect(readerPage.getByTestId('save-story')).toBeEnabled()
    const forbiddenStory = readerPage.waitForResponse(
      (response) =>
        response.request().method() === 'POST' &&
        new URL(response.url()).pathname === `/api/v1/books/${bookId}/stories`,
    )
    await readerPage.getByTestId('save-story').click()
    expect((await forbiddenStory).status()).toBe(403)
    await expect(readerPage.locator('.el-alert.error')).toContainText('读者不能修改本书内容')
    await expect(readerPage.getByTestId('story-item')).toHaveCount(1)
    await expect(readerPage.getByTestId('story-item')).not.toContainText(blockedStory)

    const forbiddenPhoto = readerPage.waitForResponse(
      (response) =>
        response.request().method() === 'POST' &&
        new URL(response.url()).pathname === `/api/v1/books/${bookId}/assets`,
    )
    await readerPage.getByTestId('photo-input').setInputFiles(PHOTO)
    expect((await forbiddenPhoto).status()).toBe(403)
    await expect(readerPage.getByTestId('asset-thumb')).toHaveCount(0)

    await readerPage.getByTestId('open-members').click()
    await expect(readerPage).toHaveURL(new RegExp(`#/books/${bookId}/members$`))
    await expect(readerPage.getByText(reader.email, { exact: true })).toBeVisible()
    await expect(readerPage.getByTestId('member-email')).toHaveCount(0)
    await expect(readerPage.getByTestId('create-invite')).toHaveCount(0)
    await expect(readerPage.locator('table select')).toHaveCount(0)
    await expect(readerPage.getByRole('button', { name: '移出', exact: true })).toHaveCount(0)

    await ownerPage.reload()
    const readerRow = ownerPage.getByTestId(`member-row-${reader.id}`)
    await expect(readerRow).toContainText(reader.email)
    await expect(readerRow).toContainText(ROLE_LABELS.READER)
    await chooseRole(ownerPage, `member-role-${reader.id}`, 'COLLABORATOR')
    await expect(ownerPage.getByText('成员角色已更新', { exact: true })).toBeVisible()
    await expect(readerRow).toContainText(ROLE_LABELS.COLLABORATOR)
    expect(await memberRole(request, owner.token, bookId, reader.id)).toBe('COLLABORATOR')

    await readerPage.goto(`/#/books/${bookId}`)
    await expect(readerPage.getByRole('heading', { name: title })).toBeVisible()
    const collaboratorStory = '成为协作者以后，我在书里补写了这一小段。家里人都说，这像把旧相册又翻过了一页。'
    await readerPage.getByTestId('story-input').fill(collaboratorStory)
    const allowedStory = readerPage.waitForResponse(
      (response) =>
        response.request().method() === 'POST' &&
        new URL(response.url()).pathname === `/api/v1/books/${bookId}/stories`,
    )
    await readerPage.getByTestId('save-story').click()
    expect((await allowedStory).status()).toBe(201)
    await expect(readerPage.getByTestId('story-item')).toHaveCount(2)
    await expect(readerPage.getByTestId('story-item').first()).toContainText(collaboratorStory)

    await ownerPage.reload()
    await expect(readerRow).toContainText(ROLE_LABELS.COLLABORATOR)
    await readerRow.getByRole('button', { name: '移出', exact: true }).click()
    const confirm = ownerPage.locator('.el-message-box:visible')
    await expect(confirm).toContainText('移出后，这位成员将无法再查看或编辑这本书的内容。')
    const removalResponse = ownerPage.waitForResponse(
      (response) =>
        response.request().method() === 'DELETE' &&
        new URL(response.url()).pathname === `/api/v1/books/${bookId}/members/${reader.id}`,
    )
    await confirm.getByRole('button', { name: '移出', exact: true }).click()
    const removed = await removalResponse
    expect(removed.status()).toBe(200)
    await expect(ownerPage.getByText('已移出成员', { exact: true })).toBeVisible()
    await expect(ownerPage.getByTestId(`member-row-${reader.id}`)).toHaveCount(0)

    await readerPage.reload()
    await expect(readerPage.locator('.el-alert.error')).toContainText('书不存在')
    await expect(readerPage.getByTestId('story-item')).toHaveCount(0)
    const readerToken = await readerPage.evaluate(() => localStorage.getItem('echobook.token'))
    const denied = await request.get(`${API}/books/${bookId}`, {
      headers: { Authorization: `Bearer ${readerToken}` },
    })
    expect(denied.status()).toBe(404)
  } finally {
    await ownerSession.context.close()
    await readerSession.context.close()
  }
})

test('所有者可邀请讲述者：讲述者能在浏览器写讲述和上传照片，但不能管理成员', async ({ browser, request }) => {
  const owner = await registerThroughApi(request, '讲述册所有者')
  const storyteller = await registerThroughApi(request, '讲述者')
  const ownerSession = await loggedInContext(browser)
  const storytellerSession = await loggedInContext(browser)
  try {
    const ownerPage = ownerSession.page
    const storytellerPage = storytellerSession.page
    await signIn(ownerPage, owner)
    const title = `角色回归讲述者-${Date.now()}`
    const bookId = await createBookInUi(ownerPage, title)
    await ownerPage.getByTestId('open-members').click()
    await expect(ownerPage).toHaveURL(new RegExp(`#/books/${bookId}/members$`))
    const inviteUrl = await inviteLinkFromMembers(ownerPage, 'STORYTELLER')

    await acceptInviteInBrowser(storytellerPage, inviteUrl, storyteller, bookId)
    await expect(storytellerPage.getByRole('heading', { name: title })).toBeVisible()
    expect(await memberRole(request, owner.token, bookId, storyteller.id)).toBe('STORYTELLER')

    const newStory = '父亲年轻时在江边修过船，收工后常带一包热腾腾的烧饼回家。这段是讲述者在浏览器里补上的。'
    await storytellerPage.getByTestId('story-input').fill(newStory)
    const createdStory = storytellerPage.waitForResponse(
      (response) =>
        response.request().method() === 'POST' &&
        new URL(response.url()).pathname === `/api/v1/books/${bookId}/stories`,
    )
    await storytellerPage.getByTestId('save-story').click()
    expect((await createdStory).status()).toBe(201)
    await expect(storytellerPage.getByTestId('story-item')).toHaveCount(1)
    await expect(storytellerPage.getByTestId('story-item')).toContainText(newStory)
    await expect(storytellerPage.getByText('写好了，已经收进书里', { exact: true })).toBeVisible()

    const uploaded = storytellerPage.waitForResponse(
      (response) =>
        response.request().method() === 'POST' &&
        new URL(response.url()).pathname === `/api/v1/books/${bookId}/assets`,
    )
    await storytellerPage.getByTestId('photo-input').setInputFiles(PHOTO)
    expect((await uploaded).status()).toBe(201)
    await expect(storytellerPage.getByTestId('asset-thumb')).toHaveCount(1)
    await expect(storytellerPage.getByText('照片已上传', { exact: true })).toBeVisible()

    await storytellerPage.getByTestId('open-members').click()
    await expect(storytellerPage).toHaveURL(new RegExp(`#/books/${bookId}/members$`))
    await expect(storytellerPage.getByText(storyteller.email, { exact: true })).toBeVisible()
    await expect(storytellerPage.getByTestId('member-email')).toHaveCount(0)
    await expect(storytellerPage.getByTestId('create-invite')).toHaveCount(0)
    await expect(storytellerPage.locator('table select')).toHaveCount(0)
    await expect(storytellerPage.getByRole('button', { name: '移出', exact: true })).toHaveCount(0)
  } finally {
    await ownerSession.context.close()
    await storytellerSession.context.close()
  }
})
