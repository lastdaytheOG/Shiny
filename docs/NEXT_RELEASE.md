# Release v1.4.2

Release version: `1.4.2` (version code `166`). The previous published release is `v1.4.1` (version code `165`).

The release notes are maintained in [RELEASE_INFO.md](RELEASE_INFO.md) and mirrored in the app and website. The production package is `ShinyMusic-v1.4.2.apk`.

## Release checks

- Keep the application ID as `com.shiny.music`.
- Sign with the existing `shiny-release` key and verify its certificate matches v1.4.1.
- Build with `app/google-services.json` in place, or the app sends no Firebase statistics. The build stops without it.
- Publish as a stable GitHub release with tag `v1.4.2` and attach the signed APK.
- Update from the published version on a real phone before publishing.
- Do not publish until the release is approved.
