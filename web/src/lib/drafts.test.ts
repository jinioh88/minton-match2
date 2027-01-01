import { afterEach, expect, test } from "vitest";
import { clearDrafts, clearLeftDrafts, loadDraft, saveDraft } from "./drafts";

afterEach(() => sessionStorage.clear());

test("같은 회원만 이어서 적고, 다른 회원이 열면 지운다", () => {
  saveDraft("meetup", 1, { place: "체육관" });
  expect(loadDraft("meetup", 1)).toEqual({ place: "체육관" });
  expect(loadDraft("meetup", 2)).toBeNull();
  expect(loadDraft("meetup", 1)).toBeNull();
});

test("로그아웃하면 적던 것만 지운다", () => {
  sessionStorage.setItem("other", "1");
  saveDraft("meetup", 1, {});
  clearDrafts();
  expect({ ...sessionStorage }).toEqual({ other: "1" });
});

test("깨진 값은 없는 것으로 본다", () => {
  sessionStorage.setItem("draft:meetup", "{");
  expect(loadDraft("meetup", 1)).toBeNull();
});

test("남길 화면과 로그인, 가입에서는 남고 다른 화면으로 가면 지운다", () => {
  saveDraft("apply:1", 1, "안녕하세요", ["/m/1/apply", "/m/2"]);
  saveDraft("meetup", 1, {});
  for (const path of ["/m/1/apply", "/m/2", "/login", "/signup/profile"]) clearLeftDrafts(path);
  expect(loadDraft("apply:1", 1)).toBe("안녕하세요");
  clearLeftDrafts("/m/1");
  expect(loadDraft("apply:1", 1)).toBeNull();
  // 남길 화면을 정하지 않은 것은 그 화면이 스스로 지운다.
  expect(loadDraft("meetup", 1)).toEqual({});
});
