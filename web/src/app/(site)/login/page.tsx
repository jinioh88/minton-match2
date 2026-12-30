import type { Metadata } from "next";
import { LoginPage } from "@/features/auth/LoginPage";
import { safePath } from "@/lib/safe-path";
import { loginEnabled } from "@/server/config";

export const metadata: Metadata = { title: "로그인" };

export default async function Page({ searchParams }: PageProps<"/login">) {
  const { from, error } = await searchParams;
  return (
    <LoginPage from={safePath(from)} enabled={loginEnabled()} failed={error !== undefined} />
  );
}
