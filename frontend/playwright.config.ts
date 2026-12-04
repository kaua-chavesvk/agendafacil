import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: './e2e',
  timeout: 120000,
  expect: { timeout: 20000 },
  use: {
    browserName: 'chromium',
    launchOptions: process.env.AGENDA_CHROME
      ? { executablePath: process.env.AGENDA_CHROME }
      : {},
  },
});
