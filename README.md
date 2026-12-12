<p align="center"><img src="brand/lockup-horizontal-color-dark.svg" width="360" alt="Skald"></p>

# Skald

**One app for your music, audiobooks and podcasts — streamed from your own server.**

Skald is an Android player built with Kotlin, Jetpack Compose and Material 3 Expressive. It plays
music from any Subsonic-compatible server (Navidrome, Gonic, Airsonic…) or from your phone, and
audiobooks and podcasts from Audiobookshelf, with your progress synced back to the server.

> 🚧 Early development. Milestones 1–6 are done: animated welcome, sign-in, a music library (server +
> phone) with synced lyrics, Audiobookshelf audiobooks and podcasts with chapters, speed and synced
> progress, a Home screen that picks up where you left off (even offline), a sleep timer, an
> editable queue, one search for everything, downloads to listen without a connection, and
> Android Auto.
> See the [roadmap](#roadmap).

## Planned features

- Music from a Subsonic/OpenSubsonic server and/or local files, in one library
- Audiobooks and podcasts from Audiobookshelf, with chapters and synced progress
- Media3 playback: background, notification, lock screen, Bluetooth, Android Auto
- Synced lyrics, colours taken from the album art (or your wallpaper), expressive spring animations
- Sleep timer (minutes, end of song, end of chapter), editable queue, one search across all sources
- Download albums, audiobooks and episodes; play them with no connection
- Playlists from your music server: play, create, add songs, reorder, rename, delete; save the queue as a playlist
- Home screen widget in three sizes; ▶ resumes your last song, audiobook or episode even after the app was closed
- Android Auto: your music, audiobooks and podcasts on the car screen, and "Hey Google, play … on Skald"
- Browse your libraries offline; listening progress made offline syncs when the server is back
- Credentials encrypted with the Android Keystore, never stored in plain text

## Roadmap

| Milestone | Scope | Status |
|---|---|---|
| M1 | Project skeleton, theme, animated welcome, credential store | ✅ |
| M2 | Sign in to music server and Audiobookshelf | ✅ |
| M3 | Music: browse and play (server + local) | ✅ |
| M4 | Audiobooks and podcasts: sessions, chapters, progress sync | ✅ |
| M5 | Home "Continue listening", offline library, wallpaper colours, polish | ✅ |
| M6 | Sleep timer, editable queue, unified search | ✅ |
| M7 | Downloads: albums, audiobooks and episodes for offline listening | ✅ |
| M8 | Android Auto: browse Listen now, Music, Books and Podcasts in the car; voice search | ✅ |
| M9 | Playlists: browse, play and edit your server playlists (also in the car) | ✅ |
| M10 | Home screen widget: cover, title and controls; resumes what you were listening to | ✅ |

Later: equalizer.

Architecture notes (Spanish): [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Build

Requires JDK 17+ and the Android SDK (platform 37.2).

```bash
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk (optimized; use this one on a phone)
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk (for development: much slower)
./gradlew testDebugUnitTest
```

The release build is signed with your local debug key, so it installs over a debug build
without losing accounts or downloads.

## Brand

The logo ("page & play": a page peeling off a play button) and its kit live in [`brand/`](brand/).
Typeface: Google Sans Flex (SIL Open Font License 1.1, see `brand/GoogleSansFlex-OFL.txt`).

## License

[MIT](LICENSE) © JotnarDev
