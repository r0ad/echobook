import { expect, test as setup } from '@playwright/test'

const stateFile = 'e2e/.auth/state.json'

/**
 * 复用演示账号登录一次，把 token 写进 localStorage 再保存为 storageState。
 * 后端 dev-lite 种子里有 demo@echobook.local / demo1234。
 */
setup('authenticate demo user', async ({ page, request }) => {
  const response = await request.post('http://127.0.0.1:18080/api/v1/auth/login', {
    data: { email: 'demo@echobook.local', password: 'demo1234' },
  })
  expect(response.ok()).toBeTruthy()
  const body = await response.json()
  expect(body.code).toBe('0')
  const session = body.data as { token: string; user: { id: string; email: string; displayName: string } }

  await page.goto('/')
  await page.evaluate(
    ([token, user]) => {
      localStorage.setItem('echobook.token', token)
      localStorage.setItem('echobook.user', user)
    },
    [session.token, JSON.stringify(session.user)] as const,
  )

  await page.context().storageState({ path: stateFile })
})
