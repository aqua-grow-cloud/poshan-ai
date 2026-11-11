import { defineConfig, devices } from '@playwright/test'

// Runs against the Docker Compose stack (make dev-up) with both apps on the host.
// Already-running apps are reused; otherwise Playwright starts them.
const isCi = Boolean(process.env.CI)

export default defineConfig({
  testDir: './tests',
  fullyParallel: false,
  workers: 1,
  forbidOnly: isCi,
  retries: isCi ? 1 : 0,
  reporter: isCi ? [['github'], ['html', { open: 'never' }]] : [['list']],
  use: {
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
  },
  projects: [
    {
      name: 'chromium',
      // Use the Chrome already installed (on developer machines and on GitHub runners) instead of
      // downloading a browser and its system packages on every run.
      use: { ...devices['Desktop Chrome'], channel: 'chrome' },
    },
  ],
  webServer: [
    {
      command: './gradlew bootRun --console=plain',
      cwd: '../poshan-api',
      env: { SPRING_PROFILES_ACTIVE: 'local' },
      url: 'http://localhost:8080/actuator/health',
      reuseExistingServer: true,
      timeout: 180_000,
    },
    {
      command: 'npm run dev',
      cwd: '../poshan-web',
      url: 'http://localhost:5173',
      reuseExistingServer: true,
      timeout: 60_000,
    },
  ],
})
