# Changelog

All notable changes to **Verse** (`com.senrei.verse`) are documented here. Series `1.x` carries codename **Abstergo**; series `2.x` carries codename **Animus**.

## [v2.0.1] — Animus

### Media Notification
- **Rounded Repeat & Shuffle icons**: replaced the solid-square Material `*_on` notification glyphs with organic rounded-stroke transparent vectors matching the Verse player (`repeat.xml` / `FlagshipTransport`), with muted opacity when off and a crisp active dot indicator when enabled (`Repeat Off / All / One`, `Shuffle Off / On`).

### Artist & Album Pages
- **Separated Global (YouTube) & Personal (Local) listening stats**: kept public YouTube metadata (`monthly listeners`, `subscribers`, release details) cleanly separated from the user's offline Room DB listening history.
- **Session-cached YouTube global plays**: lazily fetches and caches YouTube `viewCount` via `CatalogBackend.getMediaInfo` for Artist Top Songs and Album tracks (e.g. `45.2M plays`), with safe concurrency and offline skip.
- **Dedicated Personal Listening Strip & track badges**: shows a frosted ambient-glass *Your listening* / *You played this* strip (with local headphones icon, play count, listening duration, and `Local` pill) plus compact `×` play count badges on played tracks — automatically hidden when unplayed (`0 plays`).

### Profile Popup & Settings
- **Monochrome dot-grid Profile Popup**: restored the compact `256dp` architectural dot-grid hero card matching the Hub (clean avatar with silent 1-tap edit, zero sticker/glow clutter), 2 tactile primary tiles (*Edit Home / Edit Profile*, *Settings*), and 1 slim row of monochrome pills (*Stats*, inverted *Offline*).
- **Restored Illustrated Bento Settings + Hardware Deck**: brought back Mochy's custom Canvas-illustrated Bento Grid (`SettingsGridView.kt`) with card-expand transitions, Grid/List switcher, hairline borders, tactile press-scale, live monochrome micro-status pills (`Smart Q`, active modules, `Backup · Scan`), geometric line-art replacing the mascot on *Module Store*, and a single slim monochrome **Hardware Deck** quick strip (*Offline · Smart Queue · Auto-Export · Rotate*).

### Verse Signature Player & Fullscreen Lyrics
- **Dual-Seam-Locked `1:1 Square` & Optical Center `Rounded Card`**: fixed top/bottom color clashing on `1:1 Square` by extracting an un-mirrored `topEdge` strip alongside the bottom-locked mesh row, added 17-stop smoothstep S-curve dissolves top (`0→16%`) and bottom (`76→100%`), and balanced both `1:1 Square` and `Rounded Card` (`22dp` gutter) with optical vertical centering (`BiasAlignment(0f, 0.18f)`) without moving bottom controls.
- **Logo-only fullscreen lyrics buttons**: converted the top-right **Live Sync** pill and bottom-left **Lyrics Source** pill to crisp icon-only circular buttons matching the bottom-right controls.
- **Apple-tier audio quality badges**: added official **Dolby Double-D** (`ic_dolby_double_d.xml`) alongside the official Apple Lossless wave (`ic_bitchord_lossless.xml`), tiered display (`Hi-Res Lossless`, `Lossless`, `Dolby Atmos`, `Dolby Audio`, and clean icon-free typography for `OPUS / AAC / HE-AAC / VORBIS / MP3`), plus an **Apple / Technical** badge style toggle in *Edit Player*.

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

### Sources & Offline Playback
- **Explicit over Clean matching**: parses explicit metadata across Monochrome, Web modules, Spotify, and Apple Music and prefers Explicit/original editions over Clean/Censored/Radio Edit versions (automatically inverted when *Hide explicit* is enabled).
- **Downloaded songs play offline & lock source picker**: prioritizes fully downloaded copies even while online, hides *Force change* and provider search in Stream Info for downloads, and shows a `"Playing downloaded copy"` toast on badge long-press.

### Downloads
- **Honest, live progress everywhere**: synced Home's top-bar download ring directly with `downloadUtil.downloads` so active downloads never show a false checkmark, added live percentage and queued labels to the player's download card, and upgraded Android's download notification bar to display percentage alongside the progress bar.

### Home Banner, Polish & GIF Avatars
- **Smarter Hero Banner & HD covers**: prioritizes sharp square artwork over 16:9 `i.ytimg.com` thumbnails (with safe fallback upgrades), raises Hero/Speed Dial/Wrap/Gacha decode resolution, avoids adjacent slides from the same lead artist, adds **Monthly Recap**, **Liked Songs Mix**, **Offline Ready**, and **Artist Spotlight** cards, and displays a minimal slide indicator pill.
- **Full Hero Banner controls in Edit Home**: added **Home Style**, **Auto-Slide Speed** (*Off / 4s / 6s / 10s*), **Edge Blur** (*Crisp / Balanced / Soft*), **Slide Indicator**, and per-card toggles.
- **Fixed animated GIF avatars freezing on Home**: disabled Coil RAM caching for mutable local animated drawables, skipped crossfade wrapping, synced `HomeShell()`, and tied animation state to `RESUMED`.
- **Home layout polish**: eliminated stacked 34dp spacers for empty sections, balanced symmetrical Top Bar padding with a subtle avatar ring, centered & tiered **Most Played** ranks (#1–3 bright, #4+ muted), centered circular Artist subtitles, and made **Your Playlists** clickable without displaying `"Guest"`.
- **Smoother Mini Player swipe**: improved horizontal drag detection using accumulated delta and lighter thresholds so swiping left/right reliably skips Next/Previous across the queue.

### Profile Popup, Open Hub, Settings & Module Manager
- **Redesigned Profile Quick Popup**: replaced Mochy dot-grid with a Verse Ambient Glass header (1-tap edit badge, status line, `Open Hub →`), balanced 2×2 quick actions (*Edit Home/Profile · Stats · Downloads · Settings*), and a 1-tap Offline Mode toggle.
- **Simplified Open Hub (4 cards)**: keeps **Open Settings · Listening Stats · Provider Health · Module Manager** and replaces the `"MOCHY"` watermark with `"VERSE"`.
- **Verse Grouped Settings**: replaced the Mochy Grid/List front page with **Quick Controls** (*Offline · Smart Queue · Auto-Export · Rotate*) and clean grouped cards (`SOUND & PLAYBACK`, `PLAYER & LOOK`, `STORAGE & SYSTEM`, `EXTENSIONS`), removed *Larp mode* from App Behaviour, moved *Scan Music/Verse* & *Settings JSON Backup/Restore* into **Storage**, and moved *Reset Smart Queue* into **Playback**.
- **Cleaner Module Manager & App Nodes**: removed unused *Minigames* and upstream *Special* shelves (disabling upstream specials polling), auto-hides empty *Looks* / *Integrations* / *Audio FX* shelves, scrubs remaining `"Mochy"` display text (`Preload animations`, `Verse-preserve`, App Nodes display labels).

## [v1.2.2] — Abstergo

### Verse Signature Player
- **Cleaner bottom edge**: removed the bottom-center swipe-up chevron/hint overlay (the swipe-up gesture itself remains active).
- **Balanced vertical proportions**: tightened top cover spacing (`insets.top + 22dp`) in Rounded Card mode when the drag handle is hidden, refined bottom padding (`insets.bottom + 10dp`), and balanced `14dp` spacing above and below the 5-button transport row.
- **Status bar visible by default**: enabled **Top bar** (Android status bar) by default on the open player (`PlayerStatusBarDefault = true`).

## [v1.2.1] — Abstergo

### Performance
- **Faster cold start**: offloaded non-critical startup disk I/O (storage leftover cleanup, log setup, and artist/song filter initialization) to background threads.
- **Provider auto-cooldown**: `VerseProviderHealth` automatically cools down failing third-party stream addons for 3 minutes after 3 consecutive failures (never affecting built-in YouTube), with a 1-tap wake pill inside Provider Health.
- **Snappier 120Hz UI**: reduced global Coil crossfade to `140ms`, added Compose compiler stability entries for new Verse models, and gated `BitChordInterludeDots` ticks to the active lifecycle.

### Animated Profile Pictures
- Added native **GIF & animated WebP** profile picture support via Coil `AnimatedImageDecoder` (`coil-gif`).
- Static cropper is bypassed automatically for animated images to preserve motion, with a 10 MB file cap, capped decode resolution, and automatic pause under Battery Saver, background, or fullscreen player.

### Cleanup
- Removed ~65 dead/unreachable legacy files (~11,600+ lines including Mochy Social, Listen Together, unused Hilt ViewModels, donation/Monochrome support leftovers, and orphan screens) and eliminated background runtime overhead (per-track DataStore writes, foreground social/shared-playlist sync, and unused Search ViewModel instantiation).

## [v1.2.0] — Abstergo

### Smart Searcher
- **Fuzzy & accent-insensitive Library search**: tolerates typos (Damerau-Levenshtein), strips diacritics (`ä`/`é`/`ö`), matches across `Title + Artist + Album`, and surfaces parent albums of strongly matching local songs.
- **Typo Auto-Rescue ("Showing results for…")**: automatically rescues mistyped queries for both online catalog search and BitChord / Web Provider addons, with a 1-tap option to search the original text instead.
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
- Expanded **BitChord addon link compatibility** (`bitchord://` & query token support, default safe HTTPS CDN access for legacy addons, direct audio/FLAC proxy detection, tolerant JSON parsing, and header forwarding).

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
- Added smart auto-export for downloaded tracks and Verse Hub utility tools.
- Replaced upstream README with dedicated Verse documentation.

## [v1.0.5] — Abstergo
- Added smooth cover morph transition between player and fullscreen lyrics.
- Added flagship fullscreen lyrics controls and responsive long-press interactions.

## [v1.0.4] — Abstergo
- Added custom **Verse** navigation tab icon.
- Set BitChord player skin as default and added an **OLED** backdrop preset.
- Added long-press to rotate to next stream provider, built-in download manager support, and Verse Hub quick toggles.

## [v1.0.3] — Abstergo
- Added animated interlude lyric dots in the player lyrics strip.
- Added lyrics offset synchronization controls and *Rotate source providers* option.

## [v1.0.2] — Abstergo
- Fixed offline `StreamInfo` provider resolution.
- Added per-module HTTPS host toggle and enabled direct provider playback by default.

## [v1.0.1] — Abstergo
- Initial public **Verse** (`com.senrei.verse`) release — signed `arm64-v8a` FOSS build.
- Full Verse rebrand, `Music/Verse/Downloaded` offline audio export, authentic BitChord player UI with 2-line solid/dim lyrics, and BitChord Studio Editor.
