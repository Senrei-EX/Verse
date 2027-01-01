# Changelog

All notable changes to **Verse** (`com.senrei.verse`) are documented here. All `1.x` releases carry codename **Abstergo**.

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
- Removed all donation and Monochrome support nag popups.
- Added **Full-Bleed Square (1:1)** cover mode with zero side cropping.
- Added Sleep Timer 10s gentle fade-out, Per-Device EQ persistence, live lyrics offset fine-tuner, auto-resume for tracks >15 min, micro liked mark, *Forgotten gems* filter chip, and 120Hz micro-animations.

## [v1.1.2] — Abstergo
- Fixed mini-cover resize snap during player ↔ lyrics transition.
- Polished Splash Screen Sonic Reveal spacing and halo animation.
- Added tap Title/Artist → Album/Artist navigation, long-press Like → Add to Playlist, Output Sheet audio tools, Up Next preview pill, 1-tap Smart Radio, long-press lyric Copy/Share bar, A-B Loop engine, and 6 micro-aesthetics.

## [v1.1.1] — Abstergo
- Fixed cover blink when returning from fullscreen lyrics.
- Fixed Queue search bar clearance and refined the Verse launcher icon.
