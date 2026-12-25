import { defineConfig, devices } from "@playwright/test";

// 개발 서버(3000)와 겹치지 않게 다른 포트를 쓴다.
const port = 3100;

export default defineConfig({
  testDir: "./e2e",
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  reporter: "list",
  use: { baseURL: `http://localhost:${port}` },
  projects: [
    { name: "android-chromium", use: { ...devices["Pixel 7"] } },
    { name: "iphone-webkit", use: { ...devices["iPhone 15"] } },
  ],
  webServer: {
    command: `npm run build && npm start -- -p ${port}`,
    url: `http://localhost:${port}`,
    timeout: 120_000,
  },
});
