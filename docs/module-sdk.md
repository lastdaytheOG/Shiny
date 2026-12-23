# Shiny Module & Addon SDK

Shiny supports **three** extension formats inside **Settings → Playback → Lossless sources → Add addon or JS module**:

1. **HTTP `manifest.json` addon** (data-only server with `/search` and `/stream/{id}`)
2. **JS module pack** (`manifest.json` with `"category:music"` or `"modules"` listing `.js` scripts — compatible with BitChord/Dial packs)
3. **Standalone `.js` module** (a single HTTPS URL ending in `.js`)

Every audio URL returned by any addon or module is verified by Shiny's native engine before playback: real `fLaC` `STREAMINFO` or faststart `ALAC` header check, duration match, HTTP `206` byte-range seek support, and quality ceiling enforcement.

---

## 1. Minimal JavaScript Module (20 lines)

Host a `.js` file on HTTPS (or private LAN HTTP with opt-in enabled):

```js
module.exports = {
  async searchTracks(query, limit, context) {
    const res = await fetch(`https://example.org/api/search?q=${encodeURIComponent(query)}`);
    const data = await res.json();
    return {
      tracks: data.tracks.slice(0, limit).map(t => ({
        id: String(t.id),
        title: t.title,
        artist: t.artist,
        album: t.album || '',
        duration: Math.round(t.duration), // seconds (or ms if > 10000)
        format: 'flac',
      })),
    };
  },

  async getTrackStreamUrl(id, quality, context) {
    const res = await fetch(`https://example.org/api/stream/${encodeURIComponent(id)}?quality=${encodeURIComponent(quality)}`);
    const data = await res.json();
    return { streamUrl: data.url };
  },
};
```

### Supported exports & runtime
- Exports: CommonJS `module.exports` (`searchTracks(query, limit, context)` or `search(query, context)`, and `getTrackStreamUrl(id, quality, context)` / `getStream` / `resolveStream`) or matching global functions.
- Globals provided inside QuickJS: `fetch`, `Headers`, `URL`, `URLSearchParams`, `AbortController`, `AbortSignal.timeout(ms)`, `setTimeout`, `clearTimeout`, `atob`, `btoa`, `console` (silent), `module`, `exports`.
- Return shapes:
  - Search: array or `{ tracks / results / items: [...] }`
  - Stream: string URL or `{ streamUrl / url / stream_url }`
- Sandbox limits: **24 MB RAM**, **512 KB stack**, **12 outbound HTTP requests/call**, **2 MB max response**, **zero cookies/filesystem/Android APIs**, **SHA-256** integrity verification on stored scripts.

---

## 2. JS Module Pack (`manifest.json`)

```json
{
  "id": "com.example.pack",
  "name": "Example Lossless Pack",
  "version": "1.0.0",
  "allowDownloads": 1,
  "checkValidLossless": 0,
  "category:music": [
    {
      "id": "example-flac",
      "name": "Example FLAC",
      "author": "You",
      "version": "1.0.0",
      "type": "MODULE",
      "download": "modules/example.js",
      "tags": ["lossless", "flac", "hi-res"]
    }
  ]
}
```

---

## 3. Data-Only HTTP Addon (`manifest.json`)

```json
{
  "id": "com.example.bridge",
  "name": "Example Bridge",
  "version": "1.0.0",
  "resources": ["search", "stream"],
  "formats": ["FLAC", "ALAC"],
  "capabilities": ["Lossless", "Hi-Res"],
  "allowDownloads": 1,
  "checkValidLossless": 0,
  "settings": [
    {
      "key": "quality",
      "type": "select",
      "label": "Quality",
      "default": "lossless",
      "options": [
        { "label": "Lossless", "value": "lossless" },
        { "label": "Hi-Res", "value": "hires" }
      ]
    }
  ]
}
```

- `GET /search?q=...` returns an array or `{ tracks / results / items }`.
- `GET /stream/{id}` returns JSON `{ "url": "..." }`, redirects to HTTPS, or serves HTTP `206` native FLAC/ALAC directly.
