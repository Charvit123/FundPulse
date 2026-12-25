import { defineConfig, devices } from '@playwright/test';

const port = 4174;

export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  reporter: 'list',
  use: {
    baseURL: `http://localhost:${port}`,
    trace: 'retain-on-failure',
    // Set this to use a Chromium that is already installed instead of Playwright's own download.
    launchOptions: { executablePath: process.env.PLAYWRIGHT_CHROMIUM_PATH || undefined },
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: {
    // A separate folder, so that a test build never replaces a real one.
    command: `npx vite build --outDir dist-e2e && npx vite preview --outDir dist-e2e --port ${port}`,
    url: `http://localhost:${port}`,
    reuseExistingServer: false,
    env: { VITE_ENABLE_DESIGN_SYSTEM: 'true', VITE_API_BASE_URL: '/api/v1' },
  },
});
