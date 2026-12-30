import "server-only";

/** 웹 서버의 설정. 비밀 값이 있으므로 브라우저로 보내지 않는다. */
export function config() {
  const env = process.env;
  const siteUrl = new URL(env.SITE_URL || "http://localhost:3000").origin;
  return {
    apiBaseUrl: env.API_BASE_URL || "http://localhost:8080",
    siteUrl,
    secureCookies: siteUrl.startsWith("https://"),
    kakao: {
      // 브라우저 테스트에서 가짜 카카오로 바꾼다.
      authBaseUrl: env.KAKAO_AUTH_BASE_URL || "https://kauth.kakao.com",
      restApiKey: env.KAKAO_REST_API_KEY || "",
      clientSecret: env.KAKAO_CLIENT_SECRET || "",
      redirectUri: `${siteUrl}/api/auth/kakao/callback`,
    },
    /** 약관 문서의 주소. W07이 생기기 전에는 비어 있다. */
    termsUrl: env.TERMS_URL || "",
    privacyUrl: env.PRIVACY_URL || "",
    /** 동의받는 이용약관의 시행일. 기본값은 개발용이다. */
    termsVersion: env.TERMS_VERSION || "2026-12-01",
  };
}

/** 카카오 키나 서버 주소가 없는 곳(지금의 Vercel)에서는 로그인을 열지 않는다. */
export function loginEnabled(): boolean {
  const { kakao } = config();
  if (process.env.VERCEL && !process.env.API_BASE_URL) return false;
  return kakao.restApiKey !== "" && kakao.clientSecret !== "";
}
