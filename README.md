<p align="center"><img src="brand/banner.webp" alt="Skald — your server, every screen: your own server sending music, audiobooks and podcasts to a phone with Skald." width="100%"></p>

<p align="center">
  <a href="https://github.com/JotnarDev/skald/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/JotnarDev/skald?color=1A73E8"></a>
  <a href="https://github.com/JotnarDev/skald/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/JotnarDev/skald/total?color=3DDC84"></a>
  <a href="https://jotnardev.github.io/skald/"><img alt="Website" src="https://img.shields.io/badge/Website-jotnardev.github.io-0B57D0"></a>
  <a href="https://github.com/JotnarDev/skald/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/JotnarDev/skald?color=FFC21A"></a>
  <a href="https://github.com/JotnarDev/skald/issues"><img alt="Issues" src="https://img.shields.io/github/issues/JotnarDev/skald"></a>
  <img alt="Android 9+" src="https://img.shields.io/badge/Android-9%2B-3DDC84?logo=android&logoColor=white">
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/license-MIT-0B57D0"></a>
  <a href="https://ko-fi.com/jotnardev"><img alt="Ko-fi" src="https://img.shields.io/badge/Support_me-Ko--fi-FF5A4F?logo=kofi&logoColor=white"></a>
</p>

<p align="center">
  <a href="https://github.com/JotnarDev/skald/releases/latest"><img alt="Download APK" width="445" align="middle" src="https://img.shields.io/github/v/release/JotnarDev/skald?style=for-the-badge&label=Download%20APK&logo=android&logoColor=white&color=1A73E8"></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/JotnarDev/skald"><img alt="Get it on Obtainium" height="90" align="middle" src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png"></a>
  <br>
  <sub>Android 9+ · ~11 MB · updates itself from GitHub</sub>
</p>

<p align="center">If you like it, a ⭐ helps more people find it.</p>

**One app for your music, audiobooks and podcasts — streamed from your own server.**

Skald is an Android player built with Kotlin, Jetpack Compose and Material 3 Expressive. It plays
music from any Subsonic-compatible server (Navidrome, Gonic, Airsonic…) or from your phone, and
audiobooks and podcasts from Audiobookshelf, with your progress synced back to the server.

It runs on phones, tablets and Android TV, and in the car with Android Auto.

**[Website](https://jotnardev.github.io/skald/)** · **[Download](#download)** · **[Features](#features)** · **[Build](#build)** · **[Support](#support)**

<p align="center">
  <img src="site/img/phone-book.webp" width="230" alt="Audiobook player: cover, chapter and wavy progress bar">
  <img src="site/img/phone-lyrics.webp" width="230" alt="Synced lyrics with a translation under each line">
  <img src="site/img/phone-eq.webp" width="230" alt="Sound console: 10-band equalizer, bass boost, stereo width and balance">
</p>
<p align="center">
  <img src="site/img/tablet-player.webp" width="720" alt="Tablet layout: an album with the player as a side panel, showing translated lyrics">
</p>

> **Status:** version 0.7.10. All ten planned milestones are done and the app is in daily use;
> 0.7.0 adds recommendations to the home on phones and tablets.
> Releases 0.4.1 and 0.5.0 were about security and privacy: please update from anything earlier.
> A desktop version for Linux and Windows is in [`desktop/`](desktop/), built from source for now.
> See the [roadmap](#roadmap).

## Download

Get the latest APK from [Releases](https://github.com/JotnarDev/skald/releases/latest). Android 9 or newer.

| Device | File |
|---|---|
| Phones and tablets | `Skald-<version>-phone-tablet-arm64.apk` |
| Android TV and TV sticks (most run 32-bit Android) | `Skald-<version>-tv-arm32.apk` |
| Anything else (emulators, Chromebooks, older phones) | `Skald-<version>-universal.apk` |

Skald is not on the Play Store: Android asks once to allow installs from your browser or file manager.
Updates install over the previous version and keep your accounts and downloads. Since 0.5.0 releases are
signed with the project's own key, so an APK you built yourself can't be installed on top of them.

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
- Synced lyrics from your server (OpenSubsonic) or phone (.lrc files or embedded in MP3, FLAC and M4A), and
  optionally from LRCLIB when there are none
- Plays reported to the server ("now playing" and scrobbles); each artist and the composer in song details
- Playlists from your server: play, create, add songs, reorder, rename, delete; save the queue as a playlist.
  Other users' public playlists can be played but not edited

**With Music Tags** (optional: a tag editor that runs on your server next to Navidrome; Skald only reads from it)
- Artist details: summary, years active or "Still active", country, genres, and the band's logo from your server first
- Discography: "Discography 12/13" or "Complete discography" on the artist page, the albums and EPs you don't have yet
  (greyed out, with a MusicBrainz link), and upcoming releases. Hold a missing album for five seconds to copy
  `/album <album> <artist>`. A setting turns it all off
- Translated lyrics: each translated line sits under its original and lights up with it; a translate button
  shows or hides it, and Skald remembers your choice
- Set its address in *Settings*, or Skald tries your music server's host on port 4541. What was read is kept for
  offline use; if Music Tags can't be reached, pages look as they do without it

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
- Home screen ("Listen now") that picks up where you left off: Continue listening, your Replay, recently
  played and added albums, new episodes, downloads
- **Replay**: minutes listened, top songs, artists, books and podcasts, and a listening clock, by week, month,
  year or all time, with a story you can share. Counted on your phone plus the listening time Audiobookshelf
  keeps; nothing is sent anywhere
- Sleep timer: minutes (with fade-out), end of song or end of chapter; **shake the phone** at the end to add 5/10/15 minutes (with Undo)
- Editable queue: drag to reorder, swipe to remove, play next, add to queue
- Two queues: switch between your music and a book or podcast and each picks up where it was (song, second, shuffle, repeat); an Up next list for episodes and books that can play the next one on its own
- Instant mix from a song, album or artist that keeps going
- One search for everything (servers and phone, accent-insensitive)

**Sound**
- A sound console in the player: 10-band equalizer with presets, bass boost, stereo width, balance, volume
  levelling and speed. *Play on* picks where the sound goes and the streaming quality for the current network
- Parametric equalizer with AutoEq headphone profiles (searched only when you ask) or your own ParametricEQ.txt
- Volume levelling (ReplayGain: track, album or auto) and a crossfade that leaves albums gapless
- Each output (Bluetooth, wired, USB, speaker) keeps its own EQ, levelling and crossfade

**Offline**
- Download albums, audiobooks and episodes and play them with no connection (Wi-Fi only by default)
- Keep playlists offline (new songs download, removed ones go) and auto-download the latest podcast episodes, deleting them once heard
- Lower streaming quality on mobile data (your server converts it), "Get ahead" caching of what plays next, and a cache with a size limit
- Libraries stay browsable offline from the last copy the servers sent
- Export and import your settings, equalizer and queues to a file (never passwords or tokens)

**Everywhere**
- Android Auto: Listen now, Music, Books and Podcasts on the car screen, with search
- Voice: "Hey Google, play … on Skald" (songs, albums, audiobooks, podcasts)
- Home screen widget in three sizes; ▶ resumes your last song, audiobook or episode even when Skald is closed

**Tablets and TV**
- Tablets use the phone's new look laid out for the wide screen: the player opens as a panel on the right so
  you can keep browsing, albums show the cover beside the title and actions, artist pages get a wide photo,
  and grids gain columns
- Android TV: screens built for the remote, with a side menu, a clear white focus, an A–Z strip in the
  library, an on-screen keyboard with voice search and big player controls; Skald appears in the TV's home screen

**Look and feel**
- A Material 3 Expressive design: a floating bar that folds away as you scroll with the mini player inside,
  and the whole app tinted by the cover of what's playing
- Colours taken from the cover art, or from your wallpaper (Material You, Android 12+); pure black theme for OLED screens
- Smooth screen transitions: pages slide in like iOS, the player rises as a sheet, Android's
  back gesture follows your finger; Material shapes and colours throughout

## Getting started

1. Install the APK for your device (see [Download](#download), or [Build](#build) it yourself) and open it: the welcome screen asks which sources you use.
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

Skald only uses the servers' public APIs (and, if you run it, Music Tags' read-only `/api/skald/` endpoints). The only changes it makes on your servers are the ones you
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

**Version 0.2.0**
- Tablet layouts (side rail, two panes) and Android TV (remote control, TV home screen)
- Runs on Android 9 or newer (was 12), so it works on older TV sticks
- One APK per device type in each release
- A [website](https://jotnardev.github.io/skald/), built from [`site/`](site/) and published with GitHub Pages

**Version 0.3.0**
- Android TV screens designed for the remote: a side menu that opens when you reach it, white focus,
  an A–Z strip in the library, an on-screen keyboard with voice search, and big player controls
- Artist pages on TV with a fixed backdrop and the Cover Flow driven by the remote
- Headphone buttons resume playback even after the player has been idle for a long time
- Media controls from other apps (dynamic islands, widgets, watches) work

**Version 0.4.0**
- New look on phones: Listen now, library tabs, search with recent searches, a new player with lyrics and
  queue inside it, and settings split into sections
- Replay listening stats and the sound console with *Play on*
- Tablets get the new look, with the player as a side panel
- Music Tags support: artist details, discography with missing and upcoming albums, and translated lyrics

**Version 0.4.1**
- Security fix: other apps on the device could make Skald send requests to your server with your account
- Safer cover sharing, backup import and state files
- Music Tags access token; genre cards and *About this album* (with Music Tags)

**Version 0.5.0**
- Releases are signed with the project's own key
- Only trusted apps (system, notification access, the car) can browse your library
- Warnings before using plain HTTP, a switch for TheAudioDB and a notice when there is a new version
- Faster startup and scrolling

**Version 0.5.1**
- Replay can be shared as an image, and its story shows covers in large, each one shareable

**Version 0.6.0**
- Spanish translation; on Android 13+ the language can be chosen just for Skald
- TV: new home with what's playing, and a new player with lyrics next to the cover
- Tablet: side player in landscape only, wider mini player in portrait
- Screen reader support for the seek bar, volume, equalizer, reordering and Replay
- The cover grows from the mini player, predictive back on Android 13+, haptics

**Version 0.7.0**
- Phone and tablet home: mixes made for you, albums to discover and "Because you listen to", all worked
  out on the device from your play counts, favourites and ratings

**Version 0.7.1**
- The player cover reaches the top of the screen on tall phones and foldables
- Audiobook series: a book shows in every series it belongs to, in sequence order

**Version 0.7.2**
- Faster startup: what was saved last time shows at once and updates on top
- Away from home, the app no longer waits on the home address when it opens
- Home suggestions refresh once a day

**Version 0.7.10**
- The book page header grows with long titles or large text, so the percentage and time left are no longer cut off

**Version 0.7.9**
- A favourite button for server music in the media controls (notification, Android Auto and other apps)
- The artist logo is shared with other apps through the media session, ready for Material Island

**Version 0.7.8**
- Clear cache also removes the saved covers, so a wrong or outdated one is fetched again
- A Ko-fi support card in Settings → About, and a mention of Edda to organize your music (under construction)

**Version 0.7.7**
- Audiobooks show the current chapter's progress in the car, the notification and the player (you can switch it off)
- Android Auto: Shuffle all moved to the bottom of Music

**Version 0.7.6**
- Audiobook chapters are called by their own titles, not by their position in the list
- Android Auto: Music shows most played, recently played and recently added at once, as a grid

**Version 0.7.5**
- Home sections: choose the order and hide the ones you don't want (phone and tablet)
- A Most played section for Home, off until you turn it on

**Version 0.7.4**
- Android Auto: shuffle, repeat and skip buttons for music, icons in Music and covers that could be missing
- Foldables and tablets: the side player no longer rounds its corners over the cover

**Version 0.7.3**
- Download all your music and audiobooks with one button, with the size shown first
- Android Auto: folders open at once, previous and next chapter in books, list or grid
- Player cover: keep it filling the screen, or show it whole
- Audiobook series as stacks or a fan, each with its own screen

**Next:** installers for the desktop version, in progress in [`desktop/`](desktop/). Full roadmap (Spanish): [`docs/ROADMAP.md`](docs/ROADMAP.md).

Architecture notes (Spanish): [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Privacy

Skald talks to your own servers, and has no analytics, ads or accounts of its own. The only other services it can reach:

| Service | What is sent | When |
|---|---|---|
| [TheAudioDB](https://www.theaudiodb.com) | Artist name or MusicBrainz id | Opening an artist without a logo. Turn off in *Settings → Appearance* |
| [LRCLIB](https://lrclib.net) | Title, artist, album and length | Only with *Find lyrics online* on (off by default) |
| GitHub (AutoEq) | Nothing about your library | Only when you search for a headphone preset |
| GitHub (releases) | Nothing about you | Once a day, to tell you about a new version. Turn off in *Settings → About* |

Plain HTTP is allowed because many home servers use it; Skald warns you before using it outside your network or VPN.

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
without losing accounts or downloads. Official releases are signed again with the project's own key
(`scripts/sign-release.sh`), so a build of your own can't be installed over them: uninstall first.

There are also instrumented tests (`app/src/androidTest`) that connect to the app the way Android
Auto does and browse its catalogue. They expect a device or emulator with test accounts connected.

`scripts/api-probe.sh` saves sample responses from your own servers (read-only, secrets removed) into
`docs/api-samples/`, which is git-ignored because it contains personal data.

## Website

The website is plain HTML, CSS and JavaScript in [`site/`](site/), with no build step. Every push to `main`
that changes it is published by [`.github/workflows/pages.yml`](.github/workflows/pages.yml). The screenshots
are of the real app on a demo library: made-up artists with public-domain paintings as covers, credited in the page footer.

## Brand

The logo ("page & play": a page peeling off a play button) and its kit live in [`brand/`](brand/).
Typeface: Google Sans Flex (SIL Open Font License 1.1, see `brand/GoogleSansFlex-OFL.txt`).

## Organize your music

**Edda** is a self-hosted web app that tags and organizes your music library: tags, covers, lyrics and file
names, with undo. Its repository and website are **under construction**.

## Material Island

[**Material Island**](https://github.com/JotnarDev/material-island) is a dynamic island for Android that keeps what
you are listening to on top of any app. Skald gives it the artist logo and a favourite button for music.

## Support

Skald is free and open source. If you find it useful, you can support it on Ko-fi.

[![Support me on Ko-fi](https://img.shields.io/badge/Ko--fi-Support%20me-F5BD6F?logo=kofi&logoColor=2A1D00&labelColor=F5BD6F)](https://ko-fi.com/jotnardev)

## License

[MIT](LICENSE) © JotnarDev
