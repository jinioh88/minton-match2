import path from "node:path";
import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  // 작업 규칙은 CLAUDE.md에 두므로 AGENTS.md를 자동으로 만들지 않는다.
  agentRules: false,
  experimental: { agentUpgrade: false },
  // web 밖에 있는 shared/design-tokens를 불러오기 위해 저장소 루트를 기준으로 삼는다.
  turbopack: { root: path.join(__dirname, "..") },
};

export default nextConfig;
