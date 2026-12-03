# LMusic

A music player for Android 13 and newer, written in Kotlin with Jetpack Compose. It plays
the music on your phone first, and can also stream and download from YouTube Music and
JioSaavn. LMusic is built on top of [PixelPlayer](https://github.com/theovilardo/PixelPlayer)
(the last MIT-licensed version) and adds a Yuyu-styled look, a built-in equalizer, a richer
tag editor with metadata autofill, deeper listening analytics and a Wear OS app that works
on its own.

Made by **Abhiram NJ** ([Twilight Abhi](https://github.com/twilighty-abhi)).

## Install

1. Open the [latest release](https://github.com/Kunj-Company/LMusic-player/releases/latest)
   on your phone and download `LMusic-<version>.apk`.
2. Open the file. The first time, Android asks you to allow installs from your browser
   or **My Files** — allow it once.
3. Later releases install as updates on top. Your library, playlists and stats stay.

Every push to `main` also builds an APK — open the run under **Actions** and download it
from **Artifacts**.

## What LMusic adds

**YouTube Music and JioSaavn**
- Search, browse feeds, albums, artists and playlists, start radio and see synced lyrics,
  from redesigned pages with Feed, Library and Search tabs.
- Download songs as tagged files (`Music/LMusic/YouTube Music`, `Music/LMusic/JioSaavn`) and
  import playlists into your library. Sign in to see your own library and sync likes.
- Offline first: your phone's songs never go online, and streaming services are only searched
  when you pick their chip. Your mix uses only songs that play offline.

**Equalizer that runs inside the player**
- Simple, graphic and parametric modes, presets, bass / mid / treble, undo, hold to compare
  and a collapsible response curve.
- It processes the audio itself, so it sounds the same on every phone, speaker and headphone,
  with a separate profile per output.

**Yuyu design system**
- Ink-and-paper palette from Yuyu (light and dark), Ember accent, Yuyu radius scale.
- Bricolage Grotesque headings and Figtree text, bundled in the app.
- The now-playing screen still takes its colors from the album art.
- Settings → Appearance → **App colors** switches back to Material You wallpaper colors.

**Tag editor writes into the file**
- Title, artist, album, **album artist**, **year**, genre, track, disc, **composer**,
  lyrics, ReplayGain and embedded cover art — MP3, FLAC, M4A/AAC (plus OGG/Opus/WAV).

**Metadata autofill** (Edit song → **Autofill**)
- *From your files*: offline guesses from the filename (`01 - Artist - Title`), the
  album folder (`Artist - Album (2019)`) and what the other tracks in the folder agree on.
- *Online*: MusicBrainz search, ranked by title, artist, album and duration match,
  plus front covers from Cover Art Archive. Free, no account or API key, and only
  contacted when you tap Autofill.
- Pick a match, see each field as *now → new*, tick what you want, then Save.
  MusicBrainz IDs are stored in the file too.

**Analytics**
- A play counts after **30 seconds** of listening (shorter tracks: nearly all of it).
- Today, week, month, year, all time — or a **custom date range**.
- Listening time, plays, top songs / artists / albums / genres, listening by time of
  day and weekday, sessions, streaks — plus **skip rate**, **new songs** and **new
  artists** discovered in the period.
- History is kept for life (PixelPlayer trimmed it to two years).

**Watch app** (Wear OS 2 and newer, round and square screens)
- Works without the phone: search finds songs on the watch first, then on the phone;
  playlists can be saved to the watch and play offline.
- YouTube Music and JioSaavn search and streaming right on the watch (tap their chip in
  search). Streams switch Wi-Fi on, buffer ahead and drop quality on the phone's Bluetooth.
- Hand playback between watch and phone at the same spot, streams included.
- Bezel and crown scroll one item per click.

### New in 1.5.1

- **Report a problem** (Settings › About): opens a prefilled bug report on GitHub with a preview
  of exactly what is sent. Passwords, tokens, link parameters, e-mail and IP addresses and folder
  names are removed first, and nothing is sent automatically. Errors that used to vanish are kept
  on the phone so they can be attached.
- Smoother full player and bottom sheets; compact Library header with the tab picker in the title row.
- Clearer labels (Like, Queue, Play next), real shuffle for albums and genres, and removal of
  features that did nothing (side drawer, DJ Mashup, the old Daily Mix page, the Google Drive placeholder).

### New in 1.5

- Built-in equalizer, redesigned YouTube Music and JioSaavn pages, YouTube Music sign-in that works,
  and long YouTube songs that start in seconds.
- New Search (top result, sections, genre tiles with your own artwork), new Settings (search and the
  six settings you change most), liquid-glass navigation bar, Recap stories, smart crossfade, bedside
  clock for the sleep timer, online synced lyrics, 120 Hz.
- Backups include streamed songs, skip history and streaming settings, match your stats to songs on a
  new phone, and can run weekly on their own.

### New in 1.4

- Noise generator in Focus, Sleep space, charging screensaver (OLED-safe, Open-Meteo weather), Quick
  Settings tiles, six new widgets plus a lock-screen player, drag-to-select bottom bar.
- Screen-off gestures with pocket safeguards, source-filtered whole-library shuffle, reliable widgets,
  wider backups.

### New in 1.3

- Spaces: on-device lofi generator, lofi radio and ambience; focus timer; listening garden (with widget);
  party queue over local Wi-Fi; taste match by QR code; cover studio for songs without artwork.
- Living artwork, double-tap to like, artist story, mini-player swipes, swipe between pages, stronger
  haptics, optional shake / face-down gestures, crash reports and safe mode.

### New in 1.2

- New Home, Yuyu redesign of every screen and widget, smaller now-playing layout with sleep timer and song menu.
- Refined haptics (Off / Subtle / Full), smart shuffle, music folders to include, weekly update alerts.
- Library health with batch autofill of empty tags; weekly and monthly recaps.
- Experimental, off by default: on-device mood/genre tagging with YAMNet (Apache-2.0, bundled), mixes,
  song radio and insights. Indexing runs only while charging, idle and above 50% battery; nothing leaves the phone.

## Everything from PixelPlayer is still there

Queue with drag-and-drop, shuffle and repeat, playlists, gapless playback, sleep timer
(including end of track), folders, genres, search, lyrics, crossfade/transitions, widgets,
Chromecast, Android Auto, backups, and the other online sources (Jellyfin, Navidrome /
Subsonic, Telegram, Netease, QQ Music).

Kept from PixelPlayer as they were: widgets, Chromecast, Android Auto and the online sources
other than YouTube Music and JioSaavn.

## Report a problem

In the app: **Settings › About › Report a problem** (or search Settings for "bug"). After a
crash, LMusic offers the same report the next time it opens. Both open a prefilled
[bug report](https://github.com/Kunj-Company/LMusic-player/issues/new?template=bug.yml) on
GitHub; you need a free GitHub account to post it. You can also open an issue directly from the
[issues page](https://github.com/Kunj-Company/LMusic-player/issues/new/choose).

## Build it yourself

Open the project in Android Studio (Ladybug or newer, JDK 21) and run the `app`
configuration, or:

```bash
./gradlew :app:assembleDebug     # installs next to the release app as "LMusic D"
./gradlew :app:assembleRelease   # APK per ABI; LMusic releases ship the arm64-v8a one
./gradlew :app:testDebugUnitTest :wear:testDebugUnitTest
```

Live tests that call YouTube Music, JioSaavn or the lyrics services only run with
`YTMUSIC_LIVE=1`, `JIOSAAVN_LIVE=1` or `LYRICS_LIVE=1` set.

### Signing

APKs install as updates only when every build is signed with the same key.

- **CI default:** on its first `main` build, GitHub Actions creates a signing key and
  keeps it in the Actions cache (`lmusic-signing-key-v1`). The *Keep CI signing key
  alive* workflow touches it twice a week so it never expires.
- **Your own key (recommended for the long term):** add three repository secrets —
  `LMUSIC_KEYSTORE_B64` (the `.jks` file, base64), `LMUSIC_KEYSTORE_PASSWORD` and
  `LMUSIC_KEY_ALIAS` — and CI uses them instead. On a Mac:

  ```bash
  keytool -genkeypair -keystore lmusic.jks -alias lmusic -keyalg RSA -keysize 4096 -validity 36500
  base64 -i lmusic.jks | pbcopy   # paste as LMUSIC_KEYSTORE_B64
  ```

  Switching keys changes the signature once: uninstall the CI-signed app first
  (back up from Settings → Backup if you want to keep stats).

## Contributing

Work goes issue → branch → small commits → pull request. Each piece of work has an issue, a
branch (`feature/…`, `fix/…`, `docs/…`), commits in
[Conventional Commits](https://www.conventionalcommits.org) form (`fix(player): …`), and a pull
request that says `Closes #N`. See [CONTRIBUTING.md](CONTRIBUTING.md) and the workflow section in
[CLAUDE.md](CLAUDE.md).

## Releasing

Bump `APP_VERSION_NAME` in `gradle.properties` (e.g. `1.6.0`), add an entry to the in-app
changelog (`ChangelogBottomSheet` and `strings_lmusic_changelog.xml`) and
`release-notes/v1.6.0.md`, and merge into `main`. The workflow sees there's no release for that
version yet, builds the APK and publishes **LMusic v1.6.0** with it (and creates the tag). Pushing
a `v*` tag yourself works too. Other pushes just build an APK artifact.

Releases with several branches go through an `integration/X.Y.Z` branch first. To publish an APK
you built and tested yourself instead, pause the *Build & Release* workflow while merging and
upload it with `gh release create vX.Y.Z LMusic-X.Y.Z.apk --notes-file release-notes/vX.Y.Z.md`.

## Credits and licence

- [PixelPlayer](https://github.com/theovilardo/PixelPlayer) by theovilardo and
  contributors — this project is based on upstream commit `3903015` (12 May 2026),
  the last version released under the MIT License. See [LICENSE](LICENSE).
- Fonts: [Figtree](https://github.com/erikdkennedy/figtree),
  [Bricolage Grotesque](https://github.com/ateliertriay/bricolage),
  [Google Sans Flex](https://github.com/googlefonts/googlesans-flex) and
  [Roboto Flex](https://github.com/TypeNetwork/Roboto-Flex), SIL Open Font
  License — see [licenses/](licenses/).
- On-device audio model: [YAMNet](https://github.com/tensorflow/models/tree/master/research/audioset/yamnet) (Apache-2.0), run with TensorFlow Lite.
- Metadata: [MusicBrainz](https://musicbrainz.org) (CC0) and
  [Cover Art Archive](https://coverartarchive.org).
