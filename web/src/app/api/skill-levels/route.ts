import { callApi } from "@/server/api";
import { relay } from "@/server/handler";

// 빌드할 때 부르지 않게 한다.
export const dynamic = "force-dynamic";

export async function GET() {
  return relay(await callApi("GET", "/api/v1/skill-levels"));
}
