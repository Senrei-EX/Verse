# Changelog

All notable changes to **Verse** (`com.senrei.verse`) are documented here. Series `1.x` carries codename **Abstergo**; series `2.x` carries codename **Animus**.

## [v2.2.4] — Animus

### About Verse Sheet Layout & Scroll Fix
- **Scrollable About Verse sheet**: added vertical scrolling to `AboutVerseSheetContent` with tightened vertical spacing and a more compact halo medallion so every card and action remains accessible on smaller viewports.
- **Side-by-side action row**: placed **Check for Updates** and **Copy Build Info** in a 2-column monochrome row above **Done** so neither button is clipped off-screen.

### Instant Download → Remove Download Sync
- **Immediate status flip at 100%**: updated `DownloadExporter` to use suspending `database.withTransaction` and register exported cleanup IDs via `DownloadUtil.markExportedCleanup` before removing the duplicate ExoPlayer cache entry, keeping the song's offline/downloaded state intact.
- **Unified offline link removal**: added `DownloadUtil.removeOfflineLink` and combined `effectiveDownloadState` across `PlayerActionMenu`, `SongMenu`, `YouTubeSongMenu`, and `PlayerMenuExtras` so **Download** flips immediately to **Remove download** on completion without waiting for a refresh (and unlinking never deletes personal files on disk).
- **Startup Room state sync**: added a startup collector mirroring Room offline/local flags (excluding `LOCAL_` files) into `downloadStates`.

## [v2.2.3] — Animus

### Mini Lyric Typography Fix
- **Upright mini lyric text**: removed forced italic styling and dimming on `{bg}` lines in Verse Signature's mini lyric strip so all mini lyric text renders upright and crisp (`alpha = 0.94f`), matching Fullscreen Lyrics.

## [v2.2.2] — Animus

### Manual In-App Update Check
- **Check for Updates button**: added a **Check for Updates** button inside **About Verse** (`Profile → Verse version card`) that opens the in-app updater directly with a live forced check against `Senrei-EX/Verse` releases.

### Live GitHub Avatar Sync
- **Automatic avatar refresh**: updated GitHub profile avatars (`SenreiGithubAvatar` in Profile/About Verse and `GithubAvatar` in Credits/About) to refresh via `CachePolicy.WRITE_ONLY` when online while keeping a stable disk cache key for offline fallback, so GitHub profile picture changes sync automatically without clearing app cache.

## [v2.2.1] — Animus

### Mini Lyric Sync Fix
- **Standalone background-vocal sections**: fixed Verse Signature's mini lyric strip dropping standalone `{bg}` (center-aligned) lyric sections and falling back to `•••` interlude dots until the next lead line resumed (for example, duet/chorus tracks from YouLyPlus).
- **Synced timing & Lead-First fallback**: switched mini lyric indexing to `LyricsUtils.findCurrentLineIndex` (matching Fullscreen Lyrics with 300ms lead-in and outro handling) with Lead-First, Background-Fallback selection so overlapping ad-libs do not interrupt active lead lines while standalone `{bg}` lines display cleanly in subtle italic.

## [v2.2.0] — Animus

### In-App Updates, Changelog & Commits
- **Connected to `Senrei-EX/Verse`**: pointed the in-app updater, release changelog viewer, and commit history directly to `Senrei-EX/Verse`, with verified HTTPS GitHub release checks, `arm64` APK matching (preferring regular releases over `-fast` builds), markdown release-notes parsing, and 1-tap verified APK installs via `REQUEST_INSTALL_PACKAGES`. Upstream credits remain preserved in About and Developer Space.

### Audio Output & Live Bluetooth Codec
- **Instant output route updates**: added `AudioDeviceCallback` and A2DP/headset broadcast listeners (with delayed handshake refresh for Android 13+ / One UI routing) so connecting or disconnecting TWS, wired, or USB audio devices updates the Verse Signature output caption immediately without restarting the app.
- **Live Bluetooth codec reporting**: displays the active Bluetooth codec (`SSC`, `LDAC`, `aptX`, `LC3`) and sample rate in the Verse Signature output caption when available, and USB DAC mixer sample rate when active. Gracefully falls back when `BLUETOOTH_CONNECT` permission is not granted.
- **Remember volume per device** *(optional)*: added a toggle in **Settings → Playback** to save and safely restore media volume separately for phone speaker, Bluetooth devices, wired headsets, and USB DACs (included in Verse settings backup).

### Player Gestures & 120Hz Tactile Polish
- **Fixed Lyrics & Queue header mini-cover drag**: moved mini-cover click handling inside the header drag container across Fullscreen Lyrics and Queue so dragging down from the mini cover returns smoothly to the player just like dragging from the song title, while preserving 1-tap cover return.
- **Double-tap visual feedback & slider edge haptics**: added subtle monochrome spring feedback over the cover on double-tap play/pause (and fallback like), plus crisp haptic detents when the scrubber or volume slider hits `0%` or `100%`.

### Local `/Music` Offline Mapping Fix
- **Accurate mapping counts & reconciliation**: switched `LocalMusicSourceIndex` Room updates to suspending `database.withTransaction` to fix the *"Mapped 0 songs"* toast after linking `/Music` tracks to Offline, and added automatic reconciliation on index refresh so previously mapped tracks appear accurately in `Unmap All` and status counts.

## [v2.1.1] — Animus

### Local `/Music` Source Accuracy & Multilingual Fixes
- **Full Unicode multilingual matching**: replaced ASCII-only title/artist sanitization with Unicode-aware `NFKC → strip Latin diacritics → NFC` normalization (`\p{L}\p{Nd}`), fixing dropped matches across Japanese, Korean, Chinese, Cyrillic, Arabic, Thai, Greek, and other non-Latin libraries (including CJK brackets/separators and 1–2 character artist names).
- **Strict `/Music`-only scanning**: locked `LocalMusicSourceIndex` on Android 10+ strictly to `/Music` and its subfolders (excluding `Music/Verse/Downloaded`), automatically ignoring non-music folders (`Download/`, `Recordings/`, voice notes, etc.) and purging stale non-`/Music` cache entries on upgrade.
- **ALAC `.m4a` Lossless detection**: recognizes `.m4a`/`.mp4` files at `≥ 500 kbps` as Lossless (`ALAC`) across *Lossless Only* and quality badges.
- **Smarter title & artist normalization**: strips leading track numbers (`01. `, `03 - `), dash suffixes (`- Remastered`, `- Single Version`, `- Radio Edit`, `- From ...`), apostrophes, abbreviation dots (`T.R.I.A.D` ↔ `TRIAD`), and YouTube channel suffixes (`- Topic`, `VEVO`, `Official`).
- **Scan diagnostics**: added a concise breakdown line in *Map `/Music` to Offline* showing how many Library songs were checked and why unmatched items were skipped (`duration >±2s`, `below quality`, `artist/version`, `not in /Music`).

## [v2.1.0] — Animus

### Local `/Music` Library as Priority Source
- **Pre-indexed `MediaStore` delta engine**: added `LocalMusicSourceIndex` to index eligible audio files across `/Music` and mounted SD cards (excluding `Music/Verse/Downloaded`) in the background with cached delta metadata and `O(1)` non-blocking lookup at playback time.
- **Strict 4-rule matching**: requires exact normalized title, matching version tags (`live`, `remix`, `acoustic`, `instrumental`, `karaoke`, `slowed`, `sped up`, `demo`, `cover`, etc.), artist overlap, and strict **`±2s` duration tolerance**.
- **Configurable quality tiers** in **Settings → Storage**:
  - **Smart High** *(default)*: Lossless (`FLAC / WAV / ALAC`), `M4A / AAC ≥ 250 kbps`, `MP3 ≥ 310 kbps`, `OPUS / OGG ≥ 160 kbps`.
  - **Strict 320+**: Lossless + all lossy formats `≥ 310 kbps`.
  - **Lossless Only**: `FLAC / WAV / ALAC`.
- **Scan & Map `/Music` → Offline**: added a reviewable checklist sheet to link matching Library tracks directly to existing `/Music` files with zero file duplication, plus **Unmap All** (only unlinks inside Verse — never deletes files on disk).

### Temporary Change Source for Downloaded & Mapped Tracks
- **Offline-first with online flexibility**: downloaded and locally mapped tracks continue to play straight from disk by default, while allowing temporary session-only **Change Source** / **Search Provider** overrides (and audio badge long-press rotation) while online so you can test other formats such as FLAC.
- **Easy revert & mismatch recovery**: added **Back to Offline** pills in *Stream Info* and *Force Provider*, plus a 1-tap **Wrong local file** button in *Stream Info* that permanently unmatches/ignores a mis-matched track and switches immediately back to streaming.
- **Settings backup support**: included Local Source preferences in `VerseSettingsBackup` JSON export/import.

## [v2.0.3] — Animus

### 120Hz Motion & Display-Corner Swipe-Down
- **Display-corner continuous sheet morph**: updated Player swipe-down corners to match the device's physical display corner radius (`getRoundedCorner` on Android 12+, fallback `34dp`), morphing smoothly down to the Mini Player pill with a subtle mid-drag top edge sheen and zero sharp corners.
- **Rounded receding Home backdrop**: added matching dynamic corner rounding on the receding Home container behind the expanding and collapsing Player using a precomputed shape cache.
- **Velocity-aware Lyrics & Queue drags**: passed normalized release velocity into interactive Lyrics and Queue springs, trimmed cover launch wait to 1 frame (`ContentLag` `50ms → 20ms`), and tightened cover flight springs for snappier response.
- **Expanded Android 15+ LTPO 120Hz locking**: extended `HighRefreshWhile` coverage across `NavHost` page transitions, `ContainerTransform` cover morphs, `PopupSheet` modal sheets, and active Lyrics/Queue transitions.
- **Calibrated default 120Hz curves**: reduced non-swiped page push hold latency (`34ms → 8ms`), tuned cover morph spring (`150f → 260f`, `600ms → 380ms`), improved edge predictive-back peek (`0.22 → 0.35`), and sharpened default `MotionGroup` springs.

### Navigation Transition Fixes
- **Fixed pop-back blur/shrink regression**: stopped `composable` wrapper from inheriting `exitTransition` into `popExitTransition`, fixing unintended cover-recede blur/shrink and hard-cut exits when navigating back from 27+ routes (including Artist, History, Search, and Library pages) to an Album or Playlist.
- **Synchronized non-cover transitions**: cleared mismatched fade overrides on Home, Album, Playlist, and Search routes so entering and exiting screens move in sync without cross-bleed ghosting.
- **Refined fallback close animation**: replaced the pinhole `0px` fallback pop-exit with a clean `0.94×` scale + fade transition.

### Home & Detail Visual Polish
- **Refined Similar Artists cards**: switched to a clean borderless 2×2 circular portrait layout directly on the ambient cover tint with a subtle inline `Featured in X playlists` footer (removing nested borders, tile boxes, and pill containers).
- **Monochrome personal listening stats**: replaced the boxed Album/Artist personal stats strip with a clean monochrome typographic metadata row (`Played X times · duration` / `X plays · duration`) with a subtle `0.5dp` divider, and switched track play-count badges (`×`) to muted monochrome silver.

## [v2.0.2-hotfix] — Animus

### Player Gestures
- **Fixed swipe-down stalling on Verse Signature**: unified vertical player gestures onto `BottomSheet`'s single native gesture owner (`detectSheetDrag` + `ExpandedSwipe`), eliminating dual-handler conflicts so both quick flicks and slow hold-and-drag swipes collapse smoothly all the way to the Mini Player in a single gesture.
- **Added drag interruption cleanup**: wrapped vertical header drag handlers in `try/finally` across Fullscreen Lyrics and Queue and guarded `BottomSheetState.release` against non-finite velocities so interactive drag state can never get stuck.

## [v2.0.2] — Animus

### Player Gestures
- **Interactive hold-and-drag gestures**: upgraded Verse Signature's swipe-down (minimize to Mini Player), swipe-up (cover morph into Fullscreen Lyrics or Queue), and Lyrics/Queue header swipe-down so every transition tracks the finger 1:1, can be held mid-gesture, and cancels smoothly back into place if reversed before release.

### Home & Library Experience
- **Live 20-track History**: switched Home's *History* shelf to a live reactive query of the 20 most recently played unique tracks with the currently playing track pinned at `#1` (while keeping the 30-second listening stats threshold unchanged).
- **Refined liked indicator on Home**: moved the liked mark off track titles to a subtle monochrome silver heart (`12dp`) on the right side before `•••`, keeping long titles uncluttered.
- **Redesigned Similar Artists cards**: fixed data grouping so similar artists are properly displayed instead of dropped, renamed the shelf to **Similar Artists**, and replaced the overflowing card with a compact, balanced 2×2 grid of tappable circular artist cards plus an optional featured-playlists pill.

### Open Hub
- **Cleaner About Verse card**: removed the outer `by Senrei` pill from the Open Hub *About Verse* banner while keeping the full Creator & Maintainer spotlight card inside *About Verse* and *About App*.

## [v2.0.1] — Animus

### Media Notification
- **Rounded Repeat & Shuffle icons**: replaced the solid-square Material `*_on` notification glyphs with organic rounded-stroke transparent vectors matching the Verse player (`repeat.xml` / `FlagshipTransport`), with muted opacity when off and a crisp active dot indicator when enabled (`Repeat Off / All / One`, `Shuffle Off / On`).

### Artist & Album Pages
- **Separated public & personal listening stats**: kept public artist/album metadata (`monthly listeners`, `subscribers`, release details) cleanly separated from local offline Room DB listening history.
- **Session-cached public play counts**: lazily loads and caches public track play counts for Artist Top Songs and Album tracks with bounded concurrency and automatic offline skip.
- **Dedicated Personal Listening Strip & track badges**: shows a frosted ambient-glass *Your listening* / *You played this* strip (with local headphones icon, play count, listening duration, and `Local` pill) plus compact `×` play count badges on played tracks — automatically hidden when unplayed (`0 plays`).

### Profile Popup & Settings
- **Monochrome dot-grid Profile Popup**: restored the compact `256dp` architectural dot-grid hero card matching the Hub (clean avatar with silent 1-tap edit, zero sticker/glow clutter), 2 tactile primary tiles (*Edit Home / Edit Profile*, *Settings*), and 1 slim row of monochrome pills (*Stats*, inverted *Offline*).
- **Restored Illustrated Bento Settings + Hardware Deck**: brought back Mochy's custom Canvas-illustrated Bento Grid (`SettingsGridView.kt`) with card-expand transitions, Grid/List switcher, hairline borders, tactile press-scale, live monochrome micro-status pills (`Smart Q`, active modules, `Backup · Scan`), geometric line-art replacing the mascot on *Module Store*, and a single slim monochrome **Hardware Deck** quick strip (*Offline · Smart Queue · Auto-Export · Rotate*).

### Verse Signature Player & Fullscreen Lyrics
- **Dual-Seam-Locked `1:1 Square` & Optical Center `Rounded Card`**: fixed top/bottom color clashing on `1:1 Square` by extracting an un-mirrored `topEdge` strip alongside the bottom-locked mesh row, added 17-stop smoothstep S-curve dissolves top (`0→16%`) and bottom (`76→100%`), and balanced both `1:1 Square` and `Rounded Card` (`22dp` gutter) with optical vertical centering (`BiasAlignment(0f, 0.18f)`) without moving bottom controls.
- **Logo-only fullscreen lyrics buttons**: converted the top-right **Live Sync** pill and bottom-left **Lyrics Source** pill to crisp icon-only circular buttons matching the bottom-right controls.
- **Refined audio quality badges**: added clean tiered format badges (`Hi-Res Lossless`, `Lossless`, `Atmos`, `Surround`, and clean icon-free typography for `OPUS / AAC / HE-AAC / VORBIS / MP3`), plus a **Minimal / Technical** badge style toggle in *Edit Player*.

### About & Credits
- **Senrei (`@Senrei-EX`) creator credit**: added a monochrome Creator & Maintainer spotlight card with Senrei's GitHub profile avatar across the Open Hub *About Verse* card (`by Senrei` mini pill), the *About Verse* sheet, and the *About App* sheet (updating the spinning version ring to `VERSE`, pointing links/license/contributors to `Senrei-EX/Verse`, and preserving upstream credits for *Mochy Music* and *BitChord*).

## [v2.0.0] — Animus

> Introduces codename **Animus** for the `2.x` release series, unifying Verse's Home, Profile, Hub, Settings, and Module Manager experience alongside playback and download fixes.

### Verse Signature Player
- **Precise scrubber seeking**: fixed stale gesture closure inside `BitChordThinSlider` that froze seek duration math after the first song, and added a brief pending-seek hold with release haptic feedback.
- **Tighter cover spacing**: brought `1:1 Square` and `Rounded Card` covers closer to the song title in portrait mode while keeping the entire bottom section (title through output caption) at its exact vertical position.
- **Up Next pill at 75%**: previews the next track once playback reaches 75% of song duration instead of only the final 15 seconds.

### Lyrics
- **1-tap lyrics source switcher**: added a compact provider pill (`<Provider> ▾` / `Lyrics source ▾`) in the bottom-left corner of fullscreen lyrics, aligned with the bottom-right controls and auto-hiding in immersive scroll mode.

### Extensions & Offline Playback
- **Original edition matching**: parses explicit metadata tags across user-configured extensions and prefers original editions over edited/radio versions (automatically inverted when *Hide explicit* is enabled).
- **Local offline copies take priority**: prioritizes locally saved offline copies even while online, locks external source switching for local copies, and shows a `"Playing downloaded copy"` toast on badge long-press.

### Offline Library & Progress
- **Accurate live progress everywhere**: synced Home's top-bar offline ring directly with active queue state so in-progress items never show a premature checkmark, added live percentage and queued labels to the player card, and upgraded the Android notification bar to display percentage alongside the progress bar.

### Home Banner, Polish & GIF Avatars
- **Smarter Hero Banner & HD covers**: prioritizes sharp square cover artwork over 16:9 widescreen thumbnails (with safe fallback upgrades), raises Hero/Speed Dial/Wrap/Gacha decode resolution, avoids adjacent slides from the same lead artist, adds **Monthly Recap**, **Liked Songs Mix**, **Offline Ready**, and **Artist Spotlight** cards, and displays a minimal slide indicator pill.
- **Full Hero Banner controls in Edit Home**: added **Home Style**, **Auto-Slide Speed** (*Off / 4s / 6s / 10s*), **Edge Blur** (*Crisp / Balanced / Soft*), **Slide Indicator**, and per-card toggles.
- **Fixed animated GIF avatars freezing on Home**: disabled Coil RAM caching for mutable local animated drawables, skipped crossfade wrapping, synced `HomeShell()`, and tied animation state to `RESUMED`.
- **Home layout polish**: eliminated stacked 34dp spacers for empty sections, balanced symmetrical Top Bar padding with a subtle avatar ring, centered & tiered **Most Played** ranks (#1–3 bright, #4+ muted), centered circular Artist subtitles, and made **Your Playlists** clickable without displaying `"Guest"`.
- **Smoother Mini Player swipe**: improved horizontal drag detection using accumulated delta and lighter thresholds so swiping left/right reliably skips Next/Previous across the queue.

### Profile Popup, Open Hub, Settings & Module Manager
- **Redesigned Profile Quick Popup**: replaced Mochy dot-grid with a Verse Ambient Glass header (1-tap edit badge, status line, `Open Hub →`), balanced 2×2 quick actions (*Edit Home/Profile · Stats · Downloads · Settings*), and a 1-tap Offline Mode toggle.
- **Simplified Open Hub (4 cards)**: keeps **Open Settings · Listening Stats · Provider Health · Module Manager** and replaces the `"MOCHY"` watermark with `"VERSE"`.
- **Verse Grouped Settings**: replaced the Mochy Grid/List front page with **Quick Controls** (*Offline · Smart Queue · Auto-Export · Rotate*) and clean grouped cards (`SOUND & PLAYBACK`, `PLAYER & LOOK`, `STORAGE & SYSTEM`, `EXTENSIONS`), removed *Larp mode* from App Behaviour, moved *Scan Music/Verse* & *Settings JSON Backup/Restore* into **Storage**, and moved *Reset Smart Queue* into **Playback**.
- **Cleaner Module Manager & App Nodes**: streamlined unused shelves not needed in this personal build, auto-hides empty *Looks* / *Integrations* / *Audio FX* shelves, and aligned remaining UI labels with Verse branding (`Preload animations`, `Verse-preserve`, App Nodes display labels; upstream credits preserved in About & LICENSE).

## [v1.2.2] — Abstergo

### Verse Signature Player
- **Cleaner bottom edge**: removed the bottom-center swipe-up chevron/hint overlay (the swipe-up gesture itself remains active).
- **Balanced vertical proportions**: tightened top cover spacing (`insets.top + 22dp`) in Rounded Card mode when the drag handle is hidden, refined bottom padding (`insets.bottom + 10dp`), and balanced `14dp` spacing above and below the 5-button transport row.
- **Status bar visible by default**: enabled **Top bar** (Android status bar) by default on the open player (`PlayerStatusBarDefault = true`).

## [v1.2.1] — Abstergo

### Performance
- **Faster cold start**: offloaded non-critical startup disk I/O (storage leftover cleanup, log setup, and artist/song filter initialization) to background threads.
- **Provider auto-cooldown**: `VerseProviderHealth` automatically cools down failing user-configured extensions for 3 minutes after 3 consecutive failures (without affecting default catalog browsing), with a 1-tap wake pill inside Provider Health.
- **Snappier 120Hz UI**: reduced global Coil crossfade to `140ms`, added Compose compiler stability entries for new Verse models, and gated `BitChordInterludeDots` ticks to the active lifecycle.

### Animated Profile Pictures
- Added native **GIF & animated WebP** profile picture support via Coil `AnimatedImageDecoder` (`coil-gif`).
- Static cropper is bypassed automatically for animated images to preserve motion, with a 10 MB file cap, capped decode resolution, and automatic pause under Battery Saver, background, or fullscreen player.

### Cleanup
- Streamlined ~65 unused modules and optional online/social components not needed in this personal offline-focused build (~11,600+ lines) and reduced background runtime overhead (per-track DataStore writes, background sync loops, and unused ViewModel allocations).

## [v1.2.0] — Abstergo

### Smart Searcher
- **Fuzzy & accent-insensitive Library search**: tolerates typos (Damerau-Levenshtein), strips diacritics (`ä`/`é`/`ö`), matches across `Title + Artist + Album`, and surfaces parent albums of strongly matching local songs.
- **Typo Auto-Rescue ("Showing results for…")**: automatically rescues mistyped queries for both catalog search and user-configured extensions, with a 1-tap option to search the original text instead.
- **Albums featuring matching songs**: inside the **Album** tab, searching a popular track surfaces its parent album (filtered strictly to top official matches, skipping eponymous 1-track singles).
- **Original-track ranking boost**: keeps studio originals above unsolicited sped-up, slowed, karaoke, instrumental, or remix uploads.
- **Search by lyrics**: matches lyric phrases (and saved translations) offline from your local database and online via LRCLIB, showing a clean lyric snippet with 1-tap playback.

### Release Engineering
- **Automated release notes**: GitHub Releases now pull the matching version section directly from `CHANGELOG.md`.

## [v1.1.6] — Abstergo
- Removed dead *Verse Users* search tab and background `PeopleSearchViewModel` calls.
- Reordered search categories to **All · Music · Album · Artist · Playlist · Video · Library · Featured**.
- Integrated **Library** tab & **In your library** section directly inside Search (auto-opens in Offline Mode).
- Added 1× auto-retry, cleared sticky tab errors, fixed Service Integration retry, prefetched **Music** tab in background, added smart music URL paste detection, upgraded Web Provider rows (swipe-to-queue, quick menu, pill quality badges), and deduplicated search history case-insensitively.
- Added **Persistent Taste Memory** to Smart Queue with exponential time-decay (21-day affinity, 14-day skip) and local top-artist warmup.

## [v1.1.5] — Abstergo
- Connected Open Hub **Offline library** tile to `containerTransformSource("playlist-downloaded")` so it morphs directly into the Downloaded screen and folds back cleanly.
- Redesigned **About Verse** sheet with an animated Sonic Emblem (breathing halo rings + interactive tap ripple & haptic), spec chips (`arm64-v8a`, `FOSS Signed`, `GPL-3.0`), clickable upstream links, and 1-tap Copy Build Info.

## [v1.1.4] — Abstergo
- Wired Open Hub ID card tap back to the local **UserProfilePage** with full morph animation.
- Reorganized Open Hub into a symmetrical 2×3 **ActionTile** grid with live status indicators and modal sheets.
- Unified **Version** + **About Verse** into one animated `VerseSignatureAboutCard` with flowing acoustic waves and specular sheen.
- Renamed player skin to **Verse Signature** and built an interactive live Studio Editor (3 tappable zones + Backdrop & Gestures pills with smart top/bottom panel placement).
- Improved third-party extension compatibility with broader link handling, tolerant JSON parsing, and resilient playback fallback.

## [v1.1.3] — Abstergo
- Added **Full-Bleed Square (1:1)** cover mode with zero side cropping.
- Added Sleep Timer 10s gentle fade-out, Per-Device EQ persistence, live lyrics offset fine-tuner, auto-resume for tracks >15 min, micro liked mark, *Forgotten gems* filter chip, and 120Hz micro-animations.

## [v1.1.2] — Abstergo
- Fixed mini-cover resize snap during player ↔ lyrics transition.
- Polished Splash Screen Sonic Reveal spacing and halo animation.
- Added tap Title/Artist → Album/Artist navigation, long-press Like → Add to Playlist, Output Sheet audio tools, Up Next preview pill, 1-tap Smart Radio, long-press lyric Copy/Share bar, A-B Loop engine, and 6 micro-aesthetics.

## [v1.1.1] — Abstergo
- Fixed cover blink when returning from fullscreen lyrics.
- Fixed Queue search bar clearance and refined the Verse launcher icon.

## [v1.1.0] — Abstergo
- Fixed 1-frame album cover flicker when returning from Lyrics/Queue by keeping the flying cover overlay visible until the morph completes.
- Kept screen awake exclusively while fullscreen Lyrics is open (respecting the global Keep Screen On setting).
- Fixed Queue header right padding (`74dp` → `128dp`) so long track titles clear the Search and Like icons.
- Synced `smartQueueActive` immediately on seamless radio start, and improved Smart Queue Refresh to deprioritize previous upcoming tracks for fresher variety.
- Disabled drag-reorder handles while filtering Queue search results, and closed the expand menu first on Back press in Lyrics/Queue.
- Introduced the **Abstergo** codename for the `1.x` release series.

## [v1.0.9] — Abstergo
- Fixed alternate player top drag handle to respect the Hidden default.
- Enabled universal **Smart Queue** for all standalone non-album/non-playlist songs, including Home shelves.
- Added Smart Queue subtitle, **Refresh**, and **Clear** pills directly on Queue *Continue playing*, plus Smart Queue toggle and Reset memory tool in Verse Hub.
- Added **2-step swipe down** from fullscreen Lyrics & Queue (first swipe returns to Player, second swipe returns to Home).
- Added synchronized vertical conveyor transition for the 2-line mini lyrics strip.

## [v1.0.8] — Abstergo
- Enabled **Animated Canvas** cover overlay by default (respecting Wi-Fi only, Data Saver, carousel swipe, and morph fade).
- Defaulted top drag handle to Hidden and Volume Bar to Off for a cleaner, taller cover layout.
- Upgraded player transport row to **5 buttons** (Shuffle, Previous, Play/Pause, Next, Repeat Off/All/One) with active indicator dots.
- Added **soft glass lyric card** (Gaya B) with a gently faded second line.
- Made Output Sheet device connections explicit (disabled auto Cast discovery; added *Connect to another device* and Connect/Disconnect pill buttons).
- Refined **Smart Queue** mood preservation, enabled mood chips by default, and added Queue Search, Refresh, and Clear controls.
- Hardened AI lyrics translation parser (strip thinking tags, tolerant JSON/bracket/line fallback, mid-stream error detection) and added *Remove duplicates* to playlists.

## [v1.0.7] — Abstergo
- Simplified AI lyrics translation workflow and provider configuration.
- Polished 120Hz motion and UI transitions across player and navigation surfaces.
- Updated repository README with neutral Verse documentation.

## [v1.0.6] — Abstergo
- Added **Sonic Reveal** splash screen animation.
- Added player swipe gestures and smooth cover-to-Queue morph transition.
- Added local `Music/Verse` library organization tools and Verse Hub utilities.
- Replaced upstream README with dedicated Verse documentation.

## [v1.0.5] — Abstergo
- Added smooth cover morph transition between player and fullscreen lyrics.
- Added flagship fullscreen lyrics controls and responsive long-press interactions.

## [v1.0.4] — Abstergo
- Added custom **Verse** navigation tab icon.
- Set BitChord player skin as default and added an **OLED** backdrop preset.
- Added long-press extension rotation, offline library queue improvements, and Verse Hub quick toggles.

## [v1.0.3] — Abstergo
- Added animated interlude lyric dots in the player lyrics strip.
- Added lyrics offset synchronization controls and *Rotate source providers* option.

## [v1.0.2] — Abstergo
- Fixed offline `StreamInfo` provider resolution.
- Added per-extension HTTPS host toggle and streamlined extension playback handling.

## [v1.0.1] — Abstergo
- Initial public **Verse** (`com.senrei.verse`) release — signed `arm64-v8a` FOSS build.
- Full Verse rebrand, local `Music/Verse` library organization, BitChord-inspired player UI with 2-line solid/dim lyrics, and interactive Studio Editor.
