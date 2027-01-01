import { afterEach, expect, test } from "vitest";
import { clearDrafts, loadDraft, saveDraft } from "./drafts";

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
