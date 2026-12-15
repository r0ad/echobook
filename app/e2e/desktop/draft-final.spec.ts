import { expect, test, type APIRequestContext } from '@playwright/test'

const API = 'http://127.0.0.1:18080/api/v1'

interface DraftResponse {
  id: string
  version: number
  title: string
  paragraphs: { orderNo: number; text: string; sourceQuote: string; needsConfirmation: boolean }[]
}

async function login(request: APIRequestContext): Promise<string> {
  const response = await request.post(`${API}/auth/login`, {
    data: { email: 'demo@echobook.local', password: 'demo1234' },
  })
  expect(response.ok()).toBeTruthy()
  const body = await response.json()
  return body.data.token as string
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

async function seedPendingDraft(request: APIRequestContext) {
  const token = await login(request)
  const book = await postJson<{ id: string }>(request, token, '/books', {
    title: `最终稿选择测试-${Date.now()}`,
    subtitle: '口述回忆录',
  })
  const story = await postJson<{ id: string }>(request, token, `/books/${book.id}/stories`, {
    content: '小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼，那是我最快乐的时光。',
  })
  const first = await postJson<DraftResponse>(
    request,
    token,
    `/stories/${story.id}:generate-draft`,
  )
  const revised = await postJson<DraftResponse>(
    request,
    token,
    `/books/${book.id}/drafts/${first.id}:revise`,
    {
      baseVersion: 1,
      title: '田埂上的童年',
      paragraphs: [
        {
          text: '小时候，我常常跟着玩伴在长长的田埂上放牛，还在清清的河边捉鱼。',
          sourceQuote: '跟着玩伴在田埂上放过牛',
        },
        {
          text: '那是我最快乐的时光，直到今天还记得那阵风。',
          sourceQuote: '那是我最快乐的时光',
        },
      ],
    },
  )
  return { bookId: book.id, storyId: story.id, firstId: first.id, revisedId: revised.id }
}

test('成稿页三标签：待核对拦截→确认草稿入书→改选原话确认', async ({ page, request }) => {
  const seeded = await seedPendingDraft(request)

  await page.goto(`/#/books/${seeded.bookId}/draft?storyId=${seeded.storyId}`)

  const draftsTab = page.getByRole('tab', { name: '候选草稿' })
  const confirmedDraftTab = page.getByRole('tab', { name: '已确认入书' })
  const originalTab = page.getByRole('tab', { name: '已确认使用原话' })
  await expect(draftsTab).toBeVisible()
  await expect(confirmedDraftTab).toBeVisible()
  await expect(originalTab).toBeVisible()

  // 默认展示最新修订版；待核对段落需要先勾选才能确认。
  await expect(page.getByTestId('draft-title')).toHaveText('田埂上的童年')
  await expect(page.getByTestId('draft-paragraph').first()).toContainText('[待确认]')
  await expect(page.getByTestId('draft-paragraph')).toHaveCount(2)
  const confirmDraft = page.getByTestId('confirm-draft')
  await expect(confirmDraft).toBeDisabled()
  const ack = page.getByTestId('ack-pending-confirmations')
  await expect(ack).toBeVisible()
  await expect(ack).toHaveAccessibleName('已对照原话核对这一版')
  await expect(page.getByTestId('ack-pending-note')).toContainText('[待确认]')
  await ack.check()
  await expect(confirmDraft).toBeEnabled()
  await confirmDraft.click()

  await expect(page.getByTestId('draft-confirmed-badge')).toContainText('当前已确认入书')
  await expect(confirmDraft).toBeDisabled()

  // 已确认入书标签展示确认版本、标题与确认信息。
  await confirmedDraftTab.click()
  const confirmedDraftPanel = page.getByTestId('confirmed-draft-panel')
  await expect(confirmedDraftPanel).toContainText('v2')
  await expect(confirmedDraftPanel).toContainText('田埂上的童年')
  await expect(confirmedDraftPanel).toContainText('确认人')

  // 已确认使用原话标签：未确认时提示尚未确认，展示原话，可以直接确认原话。
  await originalTab.click()
  const originalPanel = page.getByTestId('original-final-panel')
  await expect(originalPanel).toContainText('尚未确认')
  await expect(page.getByTestId('original-story-text')).toContainText('放过牛')
  await page.getByTestId('confirm-original').click()
  await expect(page.getByTestId('original-confirmed-badge')).toContainText('当前已确认使用原话')
  await expect(page.getByTestId('original-unconfirmed-badge')).toHaveCount(0)
  await expect(originalPanel).toContainText('确认人')

  // 切回候选草稿：当前草稿不再是已确认入书版本，提示尚未入书。
  await draftsTab.click()
  await expect(page.getByTestId('draft-confirmed-badge')).toHaveCount(0)
  await expect(page.getByTestId('draft-not-selected-hint')).toContainText('尚未入书')
  await expect(page.getByTestId('draft-title')).toHaveText('田埂上的童年')

  // 切到旧版 v1 查看：不自动确认，仍能确认已确认使用原话的状态。
  await page.getByTestId('draft-version').filter({ hasText: 'v1' }).click()
  await expect(page.getByTestId('draft-title')).toContainText('小时候，我跟着玩伴')
  await confirmedDraftTab.click()
  await expect(page.getByTestId('confirmed-draft-panel')).toContainText('尚未确认入书')
  await originalTab.click()
  await expect(page.getByTestId('original-confirmed-badge')).toBeVisible()
})

test('成稿页编辑：保存新版不自动入书，确认新版生效；冲突重载不丢确认状态', async ({
  page,
  request,
}) => {
  const token = await login(request)
  const book = await postJson<{ id: string }>(request, token, '/books', {
    title: `成稿修订测试-${Date.now()}`,
    subtitle: '口述回忆录',
  })
  const storyText =
    '每到夏天，我总会想起老屋门前的那条小河。奶奶总在河边洗衣服，我在旁边捉小鱼。'
  const story = await postJson<{ id: string }>(request, token, `/books/${book.id}/stories`, {
    content: storyText,
  })
  const first = await postJson<DraftResponse>(
    request,
    token,
    `/stories/${story.id}:generate-draft`,
  )

  await page.goto(`/#/books/${book.id}/draft?storyId=${story.id}`)

  const oldTitle = page.getByTestId('draft-title')
  await expect(oldTitle).toContainText('每到夏天')
  await expect(page.getByTestId('draft-paragraph')).toHaveCount(2)
  await expect(page.getByTestId('draft-version')).toHaveCount(1)

  // 先确认 v1；之后保存新版时最终稿仍应保持 v1，直到用户确认新版。
  await page.getByTestId('confirm-draft').click()
  await expect(page.getByTestId('draft-confirmed-badge')).toContainText('当前已确认入书')

  await page.getByTestId('edit-draft').click()
  const editTitle = page.getByTestId('draft-edit-title')
  const editTexts = page.getByTestId('draft-edit-text')
  const editQuotes = page.getByTestId('draft-edit-quote')
  await expect(editTitle).toBeVisible()
  await expect(editTitle).toHaveValue(first.title)
  await expect(editTexts).toHaveCount(2)

  // 删除第二段，再追加一段新的；第一段改正文与出处。
  await page.getByTestId('draft-edit-remove').nth(1).click()
  await expect(editTexts).toHaveCount(1)
  await page.getByTestId('draft-edit-add').click()
  await expect(editTexts).toHaveCount(2)
  await editTitle.fill('老屋门前的小河')
  await editTexts.nth(0).fill('每到夏天，我总会想起老屋门前那条清清的小河。')
  await editQuotes.nth(0).fill('每到夏天，我总会想起老屋门前的那条小河')
  await editTexts.nth(1).fill('那是我童年最安静的傍晚，直到今天还常常想起。')
  await editQuotes.nth(1).fill('我在旁边捉小鱼')
  await page.getByTestId('save-draft-revision').click()

  await expect(editTitle).toHaveCount(0)
  await expect(page.getByTestId('draft-title')).toHaveText('老屋门前的小河')
  await expect(page.getByTestId('draft-paragraph')).toHaveCount(2)
  await expect(page.getByTestId('draft-paragraph').nth(0)).toContainText('清清的小河')
  await expect(page.getByTestId('draft-paragraph').nth(1)).toContainText('最安静的傍晚')
  await expect(page.getByTestId('draft-version')).toHaveCount(2)

  // 新版本不自动入书：徽标消失、提示仍在用已确认的 v1；新版有待确认段落。
  await expect(page.getByTestId('draft-confirmed-badge')).toHaveCount(0)
  const notSelectedHint = page.getByTestId('draft-not-selected-hint')
  await expect(notSelectedHint).toContainText('尚未入书')
  await expect(notSelectedHint).toContainText('仍使用已确认的 v1')
  await expect(page.getByTestId('ack-pending-confirmations')).toBeVisible()
  await expect(page.getByTestId('confirm-draft')).toBeDisabled()

  // 旧版只读可查；切回旧版不会改变确认状态，也不能编辑。
  await page.getByTestId('draft-version').filter({ hasText: /^v1/ }).click()
  await expect(page.getByTestId('draft-title')).toContainText('每到夏天')
  await expect(page.getByTestId('edit-draft')).toBeDisabled()
  await expect(page.getByTestId('draft-readonly-hint')).toContainText('历史上版本只读')
  await page.getByRole('tab', { name: '已确认入书' }).click()
  await expect(page.getByTestId('confirmed-draft-panel')).toContainText('v1')
  await expect(page.getByTestId('confirmed-draft-panel')).toContainText('每到夏天')

  // 切到最新 v2，勾选核对后确认，新版入书生效。
  await page.getByRole('tab', { name: '候选草稿' }).click()
  await page.getByTestId('draft-version').filter({ hasText: /^v2/ }).click()
  await expect(page.getByTestId('draft-title')).toHaveText('老屋门前的小河')
  await page.getByTestId('ack-pending-confirmations').check()
  await page.getByTestId('confirm-draft').click()
  await expect(page.getByTestId('draft-confirmed-badge')).toContainText('当前已确认入书')
  await page.getByRole('tab', { name: '已确认入书' }).click()
  await expect(page.getByTestId('confirmed-draft-panel')).toContainText('v2')
  await expect(page.getByTestId('confirmed-draft-panel')).toContainText('老屋门前的小河')
  await page.getByRole('tab', { name: '候选草稿' }).click()

  // 400：空标题保存失败，编辑缓冲保留、不产生新版本。
  await page.getByTestId('edit-draft').click()
  await editTitle.fill('')
  await page.getByTestId('save-draft-revision').click()
  await expect(page.getByTestId('draft-edit-error')).toBeVisible()
  await expect(editTitle).toHaveCount(1)
  await expect(page.getByTestId('draft-version')).toHaveCount(2)

  // 409：模拟请求冲突，保留用户输入与已确认的 v2；点重新载入后取回最新版并清空缓冲。
  await editTitle.fill('不应被保存的标题')
  await page.route('**/api/v1/books/*/drafts/*:revise', async (route) => {
    if (route.request().method() !== 'POST') {
      await route.continue()
      return
    }
    await route.fulfill({
      status: 409,
      contentType: 'application/json',
      body: JSON.stringify({
        code: 'EB-40902',
        message: '成稿已有更新版本，请重新载入',
        data: null,
        requestId: 'e2e-conflict',
      }),
    })
  })
  await page.getByTestId('save-draft-revision').click()
  await expect(page.getByTestId('draft-edit-error')).toContainText('成稿已有更新版本，请重新载入')
  await expect(editTitle).toHaveValue('不应被保存的标题')
  await expect(page.getByTestId('reload-draft')).toBeVisible()
  await expect(page.getByTestId('draft-version')).toHaveCount(2)
  await page.getByTestId('reload-draft').click()
  await page.unroute('**/api/v1/books/*/drafts/*:revise')

  await expect(page.getByTestId('draft-edit-title')).toHaveCount(0)
  await expect(page.getByTestId('draft-title')).toHaveText('老屋门前的小河')
  await expect(page.getByTestId('draft-confirmed-badge')).toContainText('当前已确认入书')
  await expect(page.getByTestId('draft-version')).toHaveCount(2)
})
