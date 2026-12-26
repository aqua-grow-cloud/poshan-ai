import { defineConfig, devices } from '@playwright/test'

// Runs against the Docker Compose stack (make dev-up) with both apps on the host.
// Already-running apps are reused; otherwise Playwright starts them.
const isCi = Boolean(process.env.CI)

// One installation is either the family pilot or the commercial service (ADR 0014), so each has its own run.
const isCommercial = process.env.E2E_SERVICE === 'commercial'
// For a machine where another program already uses 8080.
const apiUrl = `http://localhost:${process.env.API_PORT ?? '8080'}`

// Use the Chrome already installed (on developer machines and on GitHub runners) instead of
// downloading a browser and its system packages on every run.
const chrome = { ...devices['Desktop Chrome'], channel: 'chrome' }

export default defineConfig({
  testDir: isCommercial ? './commercial' : './tests',
  globalSetup: './check-service.ts',
  fullyParallel: false,
  workers: 1,
  forbidOnly: isCi,
  retries: isCi ? 1 : 0,
  reporter: isCi ? [['github'], ['html', { open: 'never' }]] : [['list']],
  use: {
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
  },
  projects: isCommercial
    ? [
        { name: 'sample-data', testMatch: 'sample-data.setup.ts', use: chrome },
        { name: 'chromium', use: chrome, dependencies: ['sample-data'] },
      ]
    : [{ name: 'chromium', use: chrome }],
  webServer: [
    {
      command: './gradlew bootRun --console=plain',
      cwd: '../poshan-api',
      env: {
        SPRING_PROFILES_ACTIVE: 'local',
        POSHAN_COMMERCIAL_ENABLED: String(isCommercial),
        SERVER_PORT: new URL(apiUrl).port,
      },
      url: `${apiUrl}/actuator/health`,
      reuseExistingServer: true,
      timeout: 180_000,
    },
    {
      command: 'npm run dev',
      cwd: '../poshan-web',
      env: { POSHAN_API_URL: apiUrl },
      url: 'http://localhost:5173',
      reuseExistingServer: true,
      timeout: 60_000,
    },
  ],
})
