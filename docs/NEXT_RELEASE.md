# Release v1.4.0

Release version: `1.4.0` (version code `164`). The previous published release is `v1.3.3` (version code `163`).

The release notes are maintained in [RELEASE_INFO.md](RELEASE_INFO.md) and mirrored in the app and website. The production package is `ShinyMusic-v1.4.0.apk`.

## Release checks

- Keep the application ID as `com.shiny.music`.
- Sign with the existing `shiny-release` key and verify its certificate matches v1.3.3.
- Build with `app/google-services.json` in place, or the app sends no Firebase statistics. The build stops without it.
- Publish as a stable GitHub release with tag `v1.4.0` and attach the signed APK.
- Do not publish until the release is approved.
