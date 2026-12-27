import assert from "node:assert/strict";
import { beforeEach, test } from "node:test";
import { downloadRoute, releaseApk, releaseTag } from "../src/download.js";

const FALLBACK = "https://github.com/lastdaytheOG/Shiny/releases/download/v1.4.1/ShinyMusic-v1.4.1.apk";
const NEWEST = "https://github.com/lastdaytheOG/Shiny/releases/download/v1.4.2/ShinyMusic-v1.4.2.apk";
const env = { WEB_BASE: "https://shinymusic.in", APP_DOWNLOAD_URL: FALLBACK };
const page = (...names) => names.map((name) => `<a href="/lastdaytheOG/Shiny/releases/download/v1.4.2/${name}">`).join("");
let saved, asked;

function github(latest, assets) {
  globalThis.fetch = async (address) => {
    asked.push(address);
    return address.endsWith("/latest") ? latest() : assets();
  };
}
const redirect = (to) => () => new Response(null, { status: 302, headers: { Location: to } });
const newest = redirect("https://github.com/lastdaytheOG/Shiny/releases/tag/v1.4.2");
async function target() {
  const waiting = [];
  const answer = await downloadRoute(env, { waitUntil: (work) => waiting.push(work) });
  await Promise.all(waiting);
  assert.equal(answer.status, 302);
  assert.equal(answer.headers.get("Cache-Control"), "no-store");
  return answer.headers.get("Location");
}

beforeEach(() => {
  saved = new Map();
  asked = [];
  globalThis.caches = {
    default: {
      match: async (key) => saved.get(key.url)?.clone(),
      put: async (key, value) => void saved.set(key.url, value),
    },
  };
});

test("follows the newest release even when the site still names the old one", async () => {
  github(newest, () => new Response(page("notes.txt", "ShinyMusic-v1.4.2-debug.apk", "ShinyMusic-v1.4.2.apk")));
  assert.equal(await target(), NEWEST);
  assert.equal(await target(), NEWEST);
  assert.equal(asked.length, 2);
});

test("falls back to the site's own link when GitHub can't answer", async () => {
  github(() => { throw new Error("down"); }, () => new Response(""));
  assert.equal(await target(), FALLBACK);
  github(newest, () => new Response("", { status: 429 }));
  assert.equal(await target(), FALLBACK);
  github(newest, () => new Response(page("notes.txt")));
  assert.equal(await target(), FALLBACK);
  assert.equal(saved.size, 0);
});

test("only accepts files of that release in Shiny's own repository", () => {
  assert.equal(releaseTag("https://github.com/lastdaytheOG/Shiny/releases"), null);
  assert.equal(releaseTag(null), null);
  assert.equal(releaseApk('<a href="/someone/else/releases/download/v1.4.2/a.apk">', "v1.4.2"), null);
  assert.equal(releaseApk('<a href="/lastdaytheOG/Shiny/releases/download/v1.4.1/a.apk">', "v1.4.2"), null);
});
