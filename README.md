# Viby

> Viby also has a desktop version: [vovaaa312/VibyDesktop](https://github.com/vovaaa312/VibyDesktop)

Viby is an experimental, AIMP-inspired music player for Android that turns YouTube videos and playlists into an on-device music library. Downloading, metadata extraction, queue management, playback, and app updates run on the phone; Viby does not require its own backend.

> **Project status:** personal-use beta. The main workflows are usable and now have a broad automated regression suite plus separated download, playback, YouTube, and library controllers. Dependency updates, performance profiling, and further reliability work are still needed before it should be treated as a production-ready player.

## What Viby can do

### YouTube downloads

- Accept a YouTube video or playlist URL entered in Viby or shared from the YouTube app.
- Run bundled `yt-dlp` and FFmpeg entirely on the device.
- Produce MP3 files (best VBR, 320, 192, or 128 kbit/s) or save YouTube's own AAC stream as M4A without re-encoding, with titles, artists, thumbnails, and other available metadata.
- Sign in to YouTube through a WebView and export cookies for content that requires an account.
- Update the bundled extractor daily or on demand without waiting for a Viby release.
- Refresh a previously downloaded YouTube playlist and restore the source order with the **Original YouTube order** sorting option.
- Check every downloaded YouTube playlist for new tracks when the app starts and download them in the background (can be turned off in Settings).
- Detect duplicate tracks and ask whether to reuse the existing local file instead of silently downloading it again.
- Reuse one downloaded audio file across playlists that contain the same YouTube track, avoiding duplicate storage usage.

### YouTube library integration

- Link a downloaded playlist to an owned YouTube playlist and keep confirmed additions and removals synchronized.
- Start a local **Track radio** playlist from a YouTube-backed track, with up to 50 recommendations.
- Save a generated radio snapshot as a private playlist in the signed-in YouTube account.
- Keep local-only tracks safe: YouTube-only radio and synchronization actions are hidden or rejected with an explanatory message.

### Download queue

- Download multiple playlists as independent persistent jobs.
- Pause or cancel one job without affecting the other playlists.
- Drag playlist jobs to change their execution order.
- Open an individual job and reorder or remove its pending tracks.
- Show per-track download progress as a circular overlay on darkened cover art.
- Add placeholder tracks to the destination playlist as soon as playlist metadata is available.
- When an unfinished track is selected, resolve an online stream for immediate playback and move its full download to the front of the queue.
- Persist each track's download state, retry temporary failures automatically, and resume after a network loss.
- Explain failed downloads with a classified reason (unavailable, private, age-restricted, network, out of space, and others) and offer retry, removal, or copying diagnostics.
- Check free space before each download and stop with an "out of space" error instead of filling the disk.

The current **smart download** implementation uses metadata placeholders, on-demand online playback, and full-download prioritization. It does **not** yet prefetch the first few seconds of every track in parallel.

### Playback and queues

- Background playback powered by AndroidX Media3/ExoPlayer and a media notification.
- Persistent last track, playback position, repeat state, playback queue, and exact shuffled order.
- Editable playback queue with drag-and-drop reordering and track removal.
- Queue reset that also disables shuffle.
- The currently playing track is brought into view at the top when the queue panel opens.
- Shuffle, repeat, previous/next, seeking, full player, and persistent mini player. Holding previous or next winds the track back or forward while it keeps playing.
- A heart next to the player controls adds the playing track to favorites in one tap.
- Lyrics panel opened from the lyrics button or by pulling up from the player. Synced lyrics come from LRCLIB first, then YouTube Music lyrics and YouTube manual/automatic subtitles (timed). Synced lyrics follow the song karaoke-style: the sung line is highlighted and kept in view, and tapping a line seeks to it.
- Volume leveling: every track is measured once (EBU R128 loudness) and played at a common level; quiet tracks are boosted through a limiter so they do not clip. Measuring happens while charging, and the playing and next track are measured right away.
- Smooth track changes: the end of a track fades out and the next one fades in (off, 1 s, 3 s, or a custom length up to 12 s).
- Gapless playback of MP3 files with encoder delay/padding information.
- Sleep timer: stop at the end of the current track or after any time picked in hours, minutes, and seconds, with a 15-second fade-out.

### Library

- A **Library** screen with **Tracks**, **Artists**, **Albums**, and **Folders** tabs across every playlist. Copies of the same song in several playlists appear once, and YouTube "Artist - Topic" channels are merged with the artist.
- Global search by title, artist, album, and playlist, with a clear button that also hides the keyboard.
- Filters: all, favorites, recently added, recently played, not downloaded, and failed downloads.
- Sorting by title, artist, album, date added, last played, play count, or duration, in either direction. The last tab, filter, and sort are remembered.
- Multi-select actions: play, add to the queue, play next, favorite, copy to a playlist, retry failed downloads, and delete.
- Favorites follow the song across every playlist copy; play counts and last-played times are recorded once playback actually starts.
- Album names are read from the audio tags in the background.
- Returning from an artist, album, or folder restores the previous list position.

### Playlists and interface

- Playlist-based local library backed by Room.
- Create and delete playlists, search the active playlist (with a clear button that also hides the keyboard), sort tracks, and move or copy tracks between playlists.
- Multi-select and contextual track actions, including favorites.
- Draggable scrollbars in playlists, the Library, and the playback queue for navigating hundreds of tracks.
- A shared mini player on the playlist and Library screens.
- A compact AIMP-like navigation drawer: Library, Download, and Effects on top, the playlist list below, and **Settings** at the bottom.
- One **Settings** screen with sections for playback, downloads, YouTube account, storage and backups, and app updates; each section shows its current values.
- Monochrome light and dark themes.
- Dedicated portrait, landscape, phone, and tablet layouts.
- App-scoped storage, so normal storage permissions are not required.

### Equalizer

- 20 adjustable bands from 31 Hz to 22 kHz.
- Preamp control and built-in presets.
- A graph editor that locks the selected band for the duration of a drag gesture.
- Modern `DynamicsProcessing` implementation where supported, with interpolation to the device equalizer bands on older devices.

### App updates

- Automatic daily and manual checks of the latest GitHub Release.
- Semantic-version comparison.
- APK download through Android's system `DownloadManager` with visible progress and retry handling.
- SHA-256 verification when the GitHub release asset provides a digest.
- Installation through the system Android package installer after explicit user approval.

## Storage and backups

Downloaded music is stored in:

```text
Android/data/com.example.viby/files/Music/<playlist>/
```

This avoids broad storage permissions and is accessible over USB on supported devices. It also means that Android normally removes the downloaded library when Viby is uninstalled.

The **Storage & backups** screen (drawer → **Settings**) protects the library:

- **Usage:** free space, library size, size of every playlist folder, and counts of not-downloaded, failed, and missing tracks.
- **Cleanup:** temporary `yt-dlp` files (stale ones are also removed automatically after three days), files that no track uses (listed with their folders before deletion), and the image cache. Cleanup is blocked while downloads are running.
- **Library backup:** export and import the whole library as JSON: playlists, track order, favorites, and play statistics. Paths are relative; cookies, tokens, and diagnostics are never included. Importing merges with the current library instead of duplicating tracks.
- **Playlist export:** M3U8 (relative paths, with YouTube links for tracks without a local file) or JSON, from the playlist screen menu.
- **Backup folder:** an optional folder chosen through the Storage Access Framework. Viby copies the music, one `.m3u8` per playlist, and `viby-library.json` there, manually or automatically after downloads, so the copy survives an uninstall.
- **Restore after a reinstall:** choose the same folder and tap **Restore from folder**. Tracks are re-linked to files that still exist or copied back from the folder; anything not found becomes "not downloaded" and can be re-downloaded in one tap.

## Current limitations

- Only `arm64-v8a` phones/tablets and `x86_64` emulators are included in the APK.
- The APK is large (currently roughly 117 MB) because it bundles Python, `yt-dlp`, and FFmpeg.
- Viby does not yet provide a genre view, tag editor, an Android Auto browser, widgets, or Chromecast. Track changes fade out and in rather than overlapping two tracks.
- Download throughput for large playlists still needs profiling and optimization. Jobs currently prioritize correctness and deterministic state over maximum parallelism.
- Release APKs use a permanent local signing key. CI-generated and reproducible release builds are still planned.
- The regression suite currently contains 164 local unit tests and 30 Android instrumentation tests. `lintDebug` passes without errors; remaining warnings are tracked technical debt.
- OAuth, live YouTube/yt-dlp behavior, network interruption recovery, Bluetooth/audio-focus behavior, and real update installation still require manual smoke testing.
- YouTube login cookies are sensitive data. Backup exclusions and further WebView/cookie hardening are planned.

## Roadmap

### Reliability and test coverage

- Extend the current unit, Room, parser, widget, lifecycle, portrait/landscape, and playback-persistence coverage with Room migration, process-death, long-running service, retry, and update-installation tests.
- Review and resolve the remaining Android Lint warnings.
- Fix minimum-API compatibility and update AndroidX/Media3 dependencies deliberately, with regression testing.
- Harden cookies, backup rules, WebView navigation, APK digest verification, and release signing.

### Architecture and performance

- Continue profiling the separated download pipeline and move any remaining long-running coordination into lifecycle-aware components.
- Keep UI screens thin as library, playback, and YouTube workflows gain new features.
- Persist per-track state and progress robustly across process death.
- Profile large playlists and optimize metadata extraction, audio conversion, database writes, artwork processing, and controlled concurrency.
- Investigate resumable downloads and real short-prefix prefetching without overwhelming the network, CPU, battery, or YouTube endpoints.

### Player and library completeness

- Add a home-screen widget and an Android Auto browser; consider tag editing and Chromecast later.

## Building

Requirements:

- JDK 17 or newer
- Android SDK matching the project's compile SDK
- Android Studio's bundled JDK is recommended on Windows

Windows:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

macOS/Linux:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The debug APK is generated under `app/build/outputs/apk/debug/`.
See [TESTING.md](TESTING.md) for the complete automated coverage matrix,
instrumentation-test command, device-data warning, and manual release checklist.

### Release signing

Release builds read signing credentials from the untracked `keystore.properties`
file in the project root. The local file has this format:

```properties
storeFile=signing/viby-release.jks
storePassword=your-store-password
keyAlias=viby-release
keyPassword=your-key-password
```

Build a signed APK with `./gradlew assembleRelease` (or
`.\\gradlew.bat assembleRelease` on Windows). The keystore and credentials are
intentionally ignored by Git. Losing either the keystore or its passwords makes
future in-place updates impossible, so keep an encrypted backup outside the
project and never publish these files.

## Disclaimer

Viby is a personal-use project. Downloading or copying content from YouTube may violate YouTube's Terms of Service, copyright law, or the rights of a content owner. Use Viby only with content you are authorized to download. The project is not affiliated with YouTube, Google, AIMP, or Poweramp.
