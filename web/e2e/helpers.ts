import { randomInt } from "node:crypto";
import { type BrowserContext, expect, type Page } from "@playwright/test";

/** 테스트끼리 겹치지 않는 카카오 회원 번호와 닉네임. */
export function newMember() {
  const id = String(randomInt(1, 2 ** 47));
  return { id, nickname: `t${Number(id).toString(36)}` };
}

/** 로그인 화면에서 가짜 카카오로 로그인한다. */
export async function loginWithKakao(page: Page, id: string) {
  await page.getByRole("link", { name: "카카오 로그인" }).click();
  await page.getByLabel("회원 번호").fill(id);
  await page.getByRole("button", { name: "로그인" }).click();
}

export async function agreeToTerms(page: Page) {
  await page.getByLabel("모두 확인했어요").check();
  await page.getByRole("button", { name: "다음" }).click();
}

export async function fillProfile(page: Page, nickname: string) {
  await page.getByLabel("닉네임").fill(nickname);
  await page.getByRole("button", { name: "여성" }).click();
  await page.getByRole("button", { name: "다음" }).click();
  await page.getByRole("button", { name: /^C / }).click();
  await page.getByRole("button", { name: "다음" }).click();
  await page.getByRole("button", { name: "은평구" }).click();
  await page.getByRole("button", { name: "가입 마치기" }).click();
}

/** 가입을 마치고 내 정보 화면에 있는 회원을 만든다. */
export async function signUp(page: Page) {
  const member = newMember();
  await page.goto("/login?from=/me");
  await loginWithKakao(page, member.id);
  await agreeToTerms(page);
  await fillProfile(page, member.nickname);
  await expect(page.getByRole("heading", { name: member.nickname })).toBeVisible();
  return member;
}

/** 이미 가입한 회원으로 로그인하고 `path`를 연다. */
export async function logIn(page: Page, id: string, path: string) {
  await page.goto(`/login?${new URLSearchParams({ from: path })}`);
  await loginWithKakao(page, id);
  await expectPath(page, path);
}

/** 접근 토큰만 만료된 상태로 만든다. */
export const expireAccessToken = (context: BrowserContext) =>
  context.clearCookies({ name: "access_token" });

/** 바로 가기나 뒤로 가기로 옮긴 뒤의 주소를 확인한다. */
export const expectPath = (page: Page, path: string) =>
  expect(page).toHaveURL((url) => url.pathname + url.search === path);
