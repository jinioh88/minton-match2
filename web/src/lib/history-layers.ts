/**
 * 브라우저의 뒤로 가기로 창을 닫거나 앞 단계로 돌아가게 한다.
 * 창이나 단계마다 방문 기록을 하나씩 더해 두고, 뒤로 가면 맨 위의 것에 알린다.
 */
type Layer = { onBack: () => void };

const KEY = "layerDepth";

let layers: Layer[] = [];
let depth = 0;
let traversing = false;
let scheduled = false;
let listening = false;
let settled: (() => void)[] = [];

const depthOf = (state: unknown): number =>
  typeof state === "object" && state !== null && KEY in state ? Number(state[KEY]) || 0 : 0;

function onPopState(event: PopStateEvent) {
  const next = depthOf(event.state);
  const wentBack = next < depth;
  depth = next;
  if (traversing) traversing = false;
  // 방금 연 창은 아직 기록에 없을 수 있다. 그래도 맨 위의 것부터 닫는다.
  else if (wentBack) layers.at(-1)?.onBack();
  schedule();
}

function listen() {
  if (listening) return;
  listening = true;
  // 새로 고치면 단계는 처음부터지만 방문 기록은 남아 있다. 그만큼 되돌린다.
  depth = depthOf(window.history.state);
  window.addEventListener("popstate", onPopState);
}

function schedule() {
  if (scheduled) return;
  scheduled = true;
  // 한 번에 없애고 다시 더하는 층은 기록을 그대로 쓰도록, 화면을 다 바꾼 뒤에 맞춘다.
  queueMicrotask(() => {
    scheduled = false;
    reconcile();
  });
}

function reconcile() {
  if (traversing) return;
  while (depth < layers.length) {
    depth += 1;
    window.history.pushState({ [KEY]: depth }, "");
  }
  if (depth > layers.length) {
    traversing = true;
    window.history.go(layers.length - depth);
    return;
  }
  const done = settled;
  settled = [];
  done.forEach((resolve) => resolve());
}

/** 뒤로 가면 `onBack`을 부르는 층을 더한다. 돌려준 함수로 없앤다. */
export function addLayer(onBack: () => void): () => void {
  listen();
  const layer = { onBack };
  layers.push(layer);
  schedule();
  return () => {
    const before = layers.length;
    layers = layers.filter((item) => item !== layer);
    if (layers.length !== before) schedule();
  };
}

/** 더해 둔 방문 기록을 모두 없앤다. 다른 화면으로 옮기기 전에 부른다. */
export function clearLayers(): Promise<void> {
  layers = [];
  if (!listening) return Promise.resolve();
  return new Promise((resolve) => {
    settled.push(resolve);
    schedule();
  });
}
