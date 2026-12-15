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
