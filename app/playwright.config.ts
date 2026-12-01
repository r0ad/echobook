import { defineConfig, devices } from '@playwright/test'

const backendReady = 'http://127.0.0.1:18080/api/v1/meta'

export default defineConfig({
  testDir: './e2e',
  timeout: 180_000,
  expect: { timeout: 20_000 },
  fullyParallel: false,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: 'http://127.0.0.1:5173',
    channel: 'msedge',
    headless: true,
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'setup', testDir: './e2e/setup', testMatch: /.*\.setup\.ts/ },
    {
      name: 'desktop',
      testDir: './e2e/desktop',
      dependencies: ['setup'],
      use: { ...devices['Desktop Edge'], storageState: 'e2e/.auth/state.json' },
    },
    {
      name: 'mobile',
      testDir: './e2e/mobile',
      dependencies: ['setup'],
      use: {
        ...devices['Pixel 5'],
        viewport: { width: 390, height: 844 },
        channel: 'msedge',
        isMobile: true,
        hasTouch: true,
        storageState: 'e2e/.auth/state.json',
      },
    },
    {
      name: 'visual',
      testDir: './e2e/visual',
      use: {
        ...devices['Desktop Edge'],
        viewport: { width: 1280, height: 900 },
        storageState: undefined,
      },
    },
  ],
  webServer: [
    {
      command:
        'java -jar ..\\server\\eb-bootstrap\\target\\eb-bootstrap-0.1.0-SNAPSHOT.jar --spring.profiles.active=dev-lite --server.port=18080',
      url: backendReady,
      reuseExistingServer: true,
      timeout: 240_000,
    },
    {
      command: 'pnpm dev --host 127.0.0.1 --port 5173 --strictPort',
      url: 'http://127.0.0.1:5173',
      reuseExistingServer: true,
      timeout: 120_000,
    },
  ],
})
