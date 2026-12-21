# VDownloader

A personal Android app to preview and download video or audio from YouTube, Instagram and 1,000+ other sites (anything [yt-dlp](https://github.com/yt-dlp/yt-dlp) supports). Built on [youtubedl-android](https://github.com/yausername/youtubedl-android), which bundles yt-dlp, Python and ffmpeg inside the app.

## Features

- **Paste a link or Share to the app** from YouTube, Instagram, X, Facebook, Reddit or a browser.
- **Preview** with thumbnail, title, channel, duration, site, and playlist size.
- **Video**: pick the quality (Best, 1080p, 720p…) with approximate file sizes, prefer H.264 for compatibility, embed English subtitles.
- **Audio only**: MP3, M4A or OPUS at Best, 192 or 128 kbps, with cover art and tags embedded.
- **Trim**: download just a clip by giving a start and end time.
- **Playlists**: download a whole playlist in one go.
- **Background downloads** with a progress notification, ETA and cancel button.
- **Saved where you'd expect**: videos go to `Movies/VDownloader` (Gallery) and audio to `Music/VDownloader`.
- **History** with open, share and remove.
- **Update download engine** from the ⋮ menu when a site stops working.

## Get the APK (no PC needed)

Every push to `main` builds the app on GitHub Actions.

1. Open the repo's **Releases** page (or **Actions → latest run → Artifacts**).
2. Download **VDownloader-arm64.apk** (use the arm32 one only for very old phones).
3. Open it and allow "Install unknown apps" for your browser or GitHub app.

Updates install over the previous version, because every build is signed with the same key (`app/vdownloader.keystore`).

## Build locally

Open the folder in Android Studio and press Run, or run `./gradlew assembleRelease`.

## Notes

- Requires Android 10 or newer.
- Private Instagram posts and age-restricted videos need a signed-in session, which this app doesn't support.
- The first launch takes a few seconds while the bundled Python and yt-dlp are unpacked.
- This app is for personal use. Only download content you have the right to save.
