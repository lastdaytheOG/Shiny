# Lossless audio in Shiny

Go to **Settings → Playback → Prefer lossless**. Turn on **Online FLAC** to see **Lossless sources**. The Audio page also links to Playback. Local files and saved downloads can play with online lookups disabled.

## Install from the directory

Open **Lossless sources → Add-on directory** and tap **Install** on a collection. Shiny checks the sample's metadata, HTTP byte range, FLAC header and duration before enabling it. A failed check leaves your installed sources unchanged. Tap **Test again** to recheck, or open the installed entry in **Unified source order** to adjust priority, disable it or remove it.

- **Open Albums** searches Creative Commons releases by album and artist. Its sample is [999,999 from The Slip](https://archive.org/details/nine_inch_nails_the_slip).
- **Netlabels** searches independent label releases and can identify numbered tracks from filenames. Its sample is [Forever and Ever from Nightwalker](https://archive.org/details/DWK217).

Both adapters use Internet Archive. Searches generally require album metadata. Sample verification confirms one stream at the time of the check. Availability varies by recording and network. The directory ships with Shiny and requires no account or pasted URLs. Use **Add addon** for a separate compatible manifest.

## Add a server

Use an HTTPS address trusted by your phone. For a server installed in a subdirectory include the subdirectory. Omit query parameters, fragments and credentials from the address.

- **Subsonic, OpenSubsonic or Navidrome** uses a server base URL, username and password. Shiny uses [search3](https://opensubsonic.github.io/docs/endpoints/search3/) and requests [raw audio](https://opensubsonic.github.io/docs/endpoints/stream/). The server must support Subsonic token authentication.
- **Jellyfin** uses the base URL and an access token with permission to search audio and play original files. Shiny searches [audio items](https://github.com/jellyfin/jellyfin/blob/master/Jellyfin.Api/Controllers/ItemsController.cs) and requests the [static stream](https://github.com/jellyfin/jellyfin/blob/master/Jellyfin.Api/Controllers/AudioController.cs).
- **Lossless addon** uses an HTTPS `manifest.json` URL (plus optional bearer token) exposing `search` and `stream` resources. Manifest settings are rendered automatically, `allowDownloads` and `checkValidLossless` are honored, and any addon or source can be starred as **Priority** so it runs ahead of unpinned servers and the public archives.
- **Custom FLAC API** uses a search URL and an optional bearer token. The API is data-only. Shiny does not install executable plugins.

Credentials are encrypted using Android Keystore and excluded from device backups. Changing a server or addon URL clears the password or token in the editor. Enabled online sources receive song metadata. Turn off any source you don't want contacted.

## Addon manifest contract

Provide `GET /manifest.json` returning JSON with `name`, `resources` containing `"search"` and `"stream"`, optional `id`, `version`, `description`, `allowDownloads` (`0`/`1` or boolean), `checkValidLossless` (`0`/`1` or boolean), and optional `settings` (`key`, `type`, `label`, `default`, `options`).

- `GET /search?q=...` returns a JSON array or an object with `tracks`, `results`, or `items`. Each entry should provide `id` (or `streamUrl`/`url`), `title`, `artist`/`artists`, `duration` (seconds or milliseconds), and optional `album`, `isrc`, and `format`.
- `GET /stream/{id}` either returns JSON containing `url` (`streamUrl`/`stream_url`), redirects to an HTTPS stream, or serves HTTP 206 native FLAC byte ranges directly. Authorization headers are never forwarded to a different origin.

## Custom API contract

Shiny sends a GET request with a cleaned title, a repeated artist parameter for each credit, duration in seconds, and album and ISRC when known.

```http
GET /search?title=Example&artist=First&artist=Second&duration=204&album=Album&isrc=USABC2600001
Accept: application/json
```

Return HTTP 200 with a JSON object smaller than 1 MiB. Results should include the original recording duration in seconds, all available artists and a same-origin HTTPS URL or relative path.

```json
{
  "tracks": [
    {
      "title": "Example",
      "artists": ["First", "Second"],
      "album": "Album",
      "isrc": "USABC2600001",
      "duration": 204,
      "format": "flac",
      "url": "/audio/track.flac"
    }
  ]
}
```

Use `{"tracks":[]}` for a confirmed miss. Return a non-success HTTP status for errors. Shiny checks up to 40 candidates and tries up to three matching files. Audio must be native FLAC with valid STREAMINFO and support HTTP 206 byte ranges with accurate Content-Range and a stable file size. Use a stable strong ETag when available. Authentication is sent to the same HTTPS host and port for playback and downloads.

## How playback works

- Shiny checks eligible local files first. ALAC substitution requires platform support for extracting and decoding ALAC. Music videos and ordinary offline downloads keep their original soundtrack.
- Server lookups get a head start, followed by custom APIs, then public archives. Priority 1 starts first within each tier. Requests overlap, and a ready file waits at most 0.8 seconds for a higher-ranked source, or 2.5 seconds for a starred one. A source that already had the song starts at once.
- Shiny remembers where it found a song for 30 days and checks the audio again each time. Confirmed misses last up to 6 hours per source. If a source times out or is busy, Shiny tries again by itself after about 30 seconds and once more later.
- Each source is asked with up to four phrases, from exact to simple. Live, remix and other versions are never used in place of the song you played.
- **Retry** bypasses a saved miss and provider cooldown. Cached track IDs still require fresh audio verification.
- The quality pill reflects the selected stream. The player checks duration, buffer and playback timing before blending. Different masters may still have different timing. The AudioTrack rate describes audio sent to Android. Hardware and Bluetooth processing can change the final output.
- On Android 10 and newer, tap **Download Lossless** while a verified stream is available to save it under **Downloads/Shiny**. Leave Shiny running while the transfer completes. Save only recordings you have permission to download.
