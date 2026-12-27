const REPO = "/lastdaytheOG/Shiny/releases";
const GITHUB = "https://github.com";
const KEEP_SECONDS = 30;
const HEADERS = { "User-Agent": "shinymusic.in" };

export function releaseTag(location) {
  return location?.match(/\/releases\/tag\/(v\d+(?:\.\d+)+)$/)?.[1] ?? null;
}

export function releaseApk(page, tag) {
  const start = `${REPO}/download/${tag}/`;
  const files = [...page.matchAll(/href="([^"]+\.apk)"/gi)].map((found) => found[1]);
  const file = files.find((path) => path.startsWith(start) && !path.toLowerCase().includes("debug"));
  return file ? GITHUB + file : null;
}

async function newestApk() {
  const signal = AbortSignal.timeout(5000);
  const latest = await fetch(`${GITHUB}${REPO}/latest`, { redirect: "manual", headers: HEADERS, signal });
  const tag = releaseTag(latest.headers.get("Location"));
  if (!tag) return null;
  const page = await fetch(`${GITHUB}${REPO}/expanded_assets/${tag}`, { headers: HEADERS, signal });
  return page.ok ? releaseApk(await page.text(), tag) : null;
}

export async function downloadRoute(env, ctx) {
  const cache = caches.default;
  const key = new Request(`${env.WEB_BASE}/download/newest`);
  let apk = await cache.match(key).then((saved) => saved?.text()).catch(() => null);
  if (!apk) {
    apk = await newestApk().catch(() => null);
    if (apk) {
      const saved = new Response(apk, { headers: { "Cache-Control": `max-age=${KEEP_SECONDS}` } });
      ctx.waitUntil(cache.put(key, saved).catch(() => {}));
    }
  }
  return new Response(null, {
    status: 302,
    headers: { Location: apk ?? env.APP_DOWNLOAD_URL, "Cache-Control": "no-store" },
  });
}
