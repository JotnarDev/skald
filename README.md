<p align="center"><img src="brand/lockup-horizontal-color-dark.svg" width="360" alt="Skald"></p>

# Skald

**One app for your music, audiobooks and podcasts — streamed from your own server.**

Skald is an Android player built with Kotlin, Jetpack Compose and Material 3 Expressive. It plays
music from any Subsonic-compatible server (Navidrome, Gonic, Airsonic…) or from your phone, and
audiobooks and podcasts from Audiobookshelf, with your progress synced back to the server.

**Website:** [jotnardev.github.io/skald](https://jotnardev.github.io/skald/)

> **Status:** all ten planned milestones are done and the app is in daily use. Current work is
> polish and improvements. See the [roadmap](#roadmap).

## Features

**Sources and sign-in**
- Music from a Subsonic/OpenSubsonic server and/or the music on your phone, in one library
- Audiobooks and podcasts from Audiobookshelf
- Sign in with username and password, or with an API key where the server supports it
- Two addresses per server, one account: a **home** address (your local network) and an optional **away**
  address (for example Tailscale or a VPN). Skald checks both when it starts and whenever the network
  changes (Wi-Fi ↔ mobile data, VPN on or off), uses the home one when it answers and switches on its own
  if a request can't get through. You can also pin one in *Settings › Sources › (server) › Connection*
- Credentials encrypted with the Android Keystore; never stored in plain text, in saved queues or in downloads

**Music**
- Albums (sort by added, name, artist or year; grid or list), artists, playlists and favourites; shuffle everything
- Smart lists that fill themselves from rules (favourite, stars, year, genre, artist, plays, last played, date added), kept on the phone; rate songs with stars
- Artist pages with the band's logo from [TheAudioDB](https://www.theaudiodb.com) (the name in the app font
  when there is none), a Cover Flow carousel of albums, top songs and similar artists; favourite an artist
- Synced lyrics (OpenSubsonic), plays reported to the server ("now playing" and scrobbles)
- Playlists from your server: play, create, add songs, reorder, rename, delete; save the queue as a playlist.
  Other users' public playlists can be played but not edited

**Audiobooks and podcasts**
- Chapters, and skip buttons you choose in Settings (5–30 s back, 10–60 s forward), also in the notification, headphones and the car
- *Speed & sound*: 0.5–3× in 0.05 steps, for this book only or for all; **skip silence** and **voice boost** per book
- **Bookmarks with notes**, saved in Audiobookshelf: add, list, jump, edit, delete
- **Position history**: where you were before each long jump, pause or sleep timer, with "Go back" (kept on the phone)
- Audiobooks filtered by All · In progress · Not started · Finished and sorted by recent, added, title or author;
  mark a book as finished (or not) from its page
- Podcasts: latest episodes across your shows, an Unplayed filter and Play latest on each show
- Listening sessions and progress synced with Audiobookshelf; progress made offline is sent when the server is back

**Listening**
- Media3 playback: background, notification, lock screen, Bluetooth headsets
- Home screen that picks up where you left off: Continue listening, recently played and added albums,
  new episodes, downloads
- Sleep timer: minutes (with fade-out), end of song or end of chapter; **shake the phone** at the end to add 5/10/15 minutes (with Undo)
- Editable queue: drag to reorder, swipe to remove, play next, add to queue
- One search for everything (servers and phone, accent-insensitive)

**Offline**
- Download albums, audiobooks and episodes and play them with no connection (Wi-Fi only by default)
- Instant mix from a song, album or artist that keeps going, volume levelling (ReplayGain: track, album or auto), each artist and the composer in song details
- Lyrics from your server or phone (.lrc files or embedded in MP3, FLAC and M4A), and optionally from LRCLIB when there are none; pure black theme for OLED screens
- Export and import your settings, equalizer and queues to a file (never passwords or tokens)
- Two queues: switch between your music and a book or podcast and each picks up where it was (song, second, shuffle, repeat); an Up next list for episodes and books that can play the next one on its own
- Parametric equalizer with AutoEq headphone profiles (searched only when you ask) or your own ParametricEQ.txt; each output (Bluetooth, wired, USB, speaker) keeps its own EQ, levelling and crossfade; crossfade that leaves albums gapless
- Keep playlists offline (new songs download, removed ones go) and auto-download the latest podcast episodes, deleting them once heard
- Lower streaming quality on mobile data (your server converts it), "Get ahead" caching of what plays next, and a cache with a size limit
- Libraries stay browsable offline from the last copy the servers sent

**Everywhere**
- Android Auto: Listen now, Music, Books and Podcasts on the car screen, with search
- Voice: "Hey Google, play … on Skald" (songs, albums, audiobooks, podcasts)
- Home screen widget in three sizes; ▶ resumes your last song, audiobook or episode even when Skald is closed

**Tablets and TV**
- Tablets get a side navigation rail; on wide screens the library and the open album sit side by side,
  and the player shows Up next, Lyrics and Details (or Chapters and Bookmarks for audiobooks) next to it
- Android TV: the same app with the tablet layouts, in the TV's home screen, driven with the remote

**Look and feel**
- Colours taken from the cover art, or from your wallpaper (Material You)
- Smooth screen transitions: pages slide in like iOS, the player rises as a sheet, Android's
  back gesture follows your finger; Material shapes and colours throughout

## Getting started

1. Download the APK for your device from [Releases](https://github.com/JotnarDev/skald/releases) (or see [Build](#build)) and open it: the welcome screen asks which sources you use.
2. Connect your music server and/or Audiobookshelf with your own account, and allow access to the
   music on your phone if you want it in the library.

**Two addresses:** when you connect a server, put the address you use at home in *Home address* and the
one that works from anywhere (for example your Tailscale address) in *Away address*. Covers, queues,
downloads and the offline copy are shared between both, so nothing is downloaded twice when Skald switches.

**Android Auto** only lists apps from the Play Store. To see Skald in the car, enable it once in the
Android Auto settings on your phone: tap *Version* about 10 times to unlock developer mode, then in
⋮ › *Developer settings* turn on *Unknown sources*.

**Widget:** long-press the home screen › *Widgets* › *Skald* › *Now playing*. Resize it to switch
between the small, bar and card layouts.

Skald only uses the servers' public APIs. The only changes it makes on your servers are the ones you
ask for: listening progress and plays, playlist edits, favourites, star ratings, and marking a book as finished.

**Artist logos** come from TheAudioDB. If an artist has none, you can upload one there (transparent PNG,
light colour, about 800×310, on the artist that matches its MusicBrainz entry). Once it is approved, tap
*Settings › Appearance › Artist logos › Look again* so Skald searches again without waiting 30 days.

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

**Improvements since M10**
- Continue listening can be filtered by type (All · Music · Books · Podcasts)
- New screen transitions: iOS-style motion with no-bounce springs, sheets for the player, queue,
  lyrics and chapters, predictive back gesture
- Optimized release build (R8) as the build to install: noticeably smoother than the debug build
- The player's wavy progress bar now goes flat when playback is paused from outside the app
- Full redesign from the approved design canvas, animated with Material 3 Expressive motion: setup and
  accounts, player and lyrics, settings, Home, music library, artist pages, audiobooks and podcasts
- Artist logos (TheAudioDB) that collapse into the top bar on scroll, and a Cover Flow album carousel
- One account, two addresses (home + away/Tailscale) with automatic switching
- Audiobookshelf sign-in is gentler on the server: after a failed token refresh Skald waits a minute
  instead of retrying on every request

**Next ideas:** a desktop version for Linux and Windows.

Architecture notes (Spanish): [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Build

Requires JDK 17+ and the Android SDK (platform 37.2). The Gradle daemon itself runs on JDK 25
(`gradle/gradle-daemon-jvm.properties`); Gradle downloads it automatically if it isn't installed. The app runs on Android 9 (API 28) or newer; wallpaper colours need Android 12.

```bash
./gradlew assembleRelease      # app/build/outputs/apk/release/app-<abi>-release.apk (optimized: arm64-v8a for phones and tablets,
                               # armeabi-v7a for TV sticks, universal for anything else)
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk (for development: much slower)
./gradlew testDebugUnitTest    # unit tests (JVM, no device needed)
```

The release build is signed with your local debug key, so it installs over a debug build
without losing accounts or downloads.

There are also instrumented tests (`app/src/androidTest`) that connect to the app the way Android
Auto does and browse its catalogue. They expect a device or emulator with test accounts connected.

`scripts/api-probe.sh` saves sample responses from your own servers (read-only, secrets removed) into
`docs/api-samples/`, which is git-ignored because it contains personal data.

## Brand

The logo ("page & play": a page peeling off a play button) and its kit live in [`brand/`](brand/).
Typeface: Google Sans Flex (SIL Open Font License 1.1, see `brand/GoogleSansFlex-OFL.txt`).

## License

[MIT](LICENSE) © JotnarDev
