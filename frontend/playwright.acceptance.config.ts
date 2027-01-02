import { defineConfig, devices } from '@playwright/test'
import path from 'path'

/**
 * Acceptance checks that need the real thing: a production build of the
 * website and a backend on PostgreSQL. .github/workflows/acceptance.yml starts
 * both, then runs `running`, restarts the backend, and runs `restarted`.
 */
export default defineConfig({
  testDir: path.join(__dirname, 'e2e-acceptance'),
  testIgnore: '**/android/**',
  timeout: 240_000,
  expect: { timeout: 30_000 },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: process.env.ACCEPTANCE_URL ?? 'http://localhost:3100',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
})
