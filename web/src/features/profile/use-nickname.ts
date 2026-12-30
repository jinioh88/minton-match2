import { useEffect, useRef, useState } from "react";
import { request } from "@/lib/api-client";
import { nicknameError } from "./profile";

const DEBOUNCE = 400;

/** 쓸 수 없으면 이유를, 쓸 수 있으면 `null`을 돌려준다. */
async function check(nickname: string): Promise<string | null> {
  const { available, reason } = await request<{ available: boolean; reason?: string | null }>(
    "POST",
    "/api/members/nickname-check",
    { nickname },
  );
  if (available) return null;
  return reason === "DUPLICATED"
    ? "이미 쓰는 닉네임이에요"
    : "한글, 영문, 숫자로 2~12자까지 쓸 수 있어요";
}

/** 닉네임의 형식과 중복을 확인한다. 입력을 멈춘 뒤에만 서버에 묻는다. */
export function useNickname(original = "") {
  const [value, setValue] = useState(original);
  const [error, setError] = useState<string | null>(null);
  const [checked, setChecked] = useState<string | null>(null);
  const latest = useRef(original);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);

  useEffect(() => () => clearTimeout(timer.current), []);

  /** 서버에 닿지 못하면 넘어간다. 저장할 때 다시 확인된다. */
  const ask = async (nickname: string): Promise<boolean> => {
    let result: string | null;
    try {
      result = await check(nickname);
    } catch {
      return latest.current === nickname;
    }
    // 기다리는 동안 글자가 바뀌었으면 버린다.
    if (latest.current !== nickname) return false;
    setChecked(nickname);
    setError(result);
    return result === null;
  };

  return {
    value,
    error,
    available: error === null && checked === value,
    change(nickname: string) {
      latest.current = nickname;
      setValue(nickname);
      setChecked(null);
      clearTimeout(timer.current);
      // 쓰는 중에는 짧다고 재촉하지 않고, 쓸 수 없는 글자만 바로 알린다.
      const invalid = nickname.length < 2 ? null : nicknameError(nickname);
      setError(invalid);
      if (!invalid && nickname.length >= 2 && nickname !== original) {
        timer.current = setTimeout(() => void ask(nickname), DEBOUNCE);
      }
    },
    /** 다음으로 넘어가도 되는지. */
    async validate(): Promise<boolean> {
      clearTimeout(timer.current);
      const invalid = nicknameError(value);
      if (invalid) {
        setError(invalid);
        return false;
      }
      if (value === original) return true;
      if (checked === value) return error === null;
      return ask(value);
    },
    /** 저장할 때 서버가 알려준 오류를 보여준다. */
    reject(message: string) {
      setChecked(null);
      setError(message);
    },
  };
}

export type NicknameState = ReturnType<typeof useNickname>;
