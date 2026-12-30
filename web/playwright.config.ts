import { defineConfig, devices } from "@playwright/test";

// 개발 서버(3000)와 겹치지 않게 다른 포트를 쓴다.
const port = 3100;

// 켜 둔 서버를 그대로 쓴다. 코드를 바꿨으면 서버를 다시 켜야 한다.
const reuseExistingServer = process.env.E2E_REUSE === "1";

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
  webServer: [
    {
      command: "node e2e/fake-kakao.mjs",
      url: "http://localhost:18080",
      reuseExistingServer,
    },
    {
      command: "node e2e/fake-meetups.mjs",
      url: "http://localhost:18082",
      reuseExistingServer,
    },
    {
      command: `npm run build && npm start -- -p ${port}`,
      url: `http://localhost:${port}`,
      timeout: 120_000,
      reuseExistingServer,
      // .env.local의 실제 키보다 먼저 쓰인다. 테스트는 실제 카카오에 연결하지 않는다.
      env: {
        SITE_URL: `http://localhost:${port}`,
        API_BASE_URL: "http://localhost:18082",
        KAKAO_AUTH_BASE_URL: "http://localhost:18080",
        KAKAO_REST_API_KEY: "fake-rest-api-key",
        KAKAO_CLIENT_SECRET: "fake-client-secret",
      },
    },
  ],
});
