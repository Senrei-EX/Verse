<div align="center">

<img src="assets/verse-logo.svg" width="96" height="96" alt="Verse logo" />

# Verse

**A clean, personal Android music client combining Mochy's power with BitChord's aesthetics and directly playable offline downloads.**

<p>
  <a href="https://github.com/Senrei-EX/Verse/releases/latest">
    <img src="https://img.shields.io/github/v/release/Senrei-EX/Verse?style=for-the-badge&color=111827&labelColor=1F2937&label=Release" alt="Latest Release" />
  </a>
  <a href="https://github.com/Senrei-EX/Verse/releases">
    <img src="https://img.shields.io/github/downloads/Senrei-EX/Verse/total?style=for-the-badge&color=111827&labelColor=1F2937&label=Downloads" alt="Downloads" />
  </a>
  <a href="https://github.com/Senrei-EX/Verse/actions/workflows/verse-build.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/Senrei-EX/Verse/verse-build.yml?branch=main&style=for-the-badge&labelColor=1F2937&label=Build" alt="CI Build" />
  </a>
  <img src="https://img.shields.io/badge/ABI-arm64--v8a-111827?style=for-the-badge&labelColor=1F2937" alt="ARM64" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-GPL--3.0-111827?style=for-the-badge&labelColor=1F2937" alt="GPL-3.0 License" />
  </a>
</p>

<p>
  <a href="#features">Features</a> ·
  <a href="#installation">Installation</a> ·
  <a href="#building">Building</a> ·
  <a href="#credits--license">Credits &amp; License</a>
</p>

</div>

---

## Features

### BitChord Player & Gestures
- **Authentic BitChord Layout (Default)** — Full-bleed dissolving artwork or floating rounded card, 6×6 seam-locked artwork mesh backdrop, vibrant chrome blending, live system volume slider, and 1-tap **Night / Pure OLED** preset.
- **2-Line Synced Lyrics & Interlude Dots** — Solid active line over a softly dimmed next line, animated 3-dot intro/interlude indicators, and lyrics offset support.
- **Smooth Cover Morph Pages** — Seamless cover morphing into both **Fullscreen Lyrics** (`BitChordLyricsPage`) and **Queue** (`BitChordQueuePage`), complete with bottom-right Flagship action buttons (`^` menu, Like / Shuffle / Infinite Queue) and scroll-to-hide fullscreen mode.
- **Customizable Gestures** — Configurable **Swipe Up** action (*Lyrics / Queue / Stream Info / Off*) with a subtle rising hint pill, **Double-Tap Cover** (*Like + Heart Burst / Play-Pause / Off*), **Long-Press Cover** for the Studio Editor, **Hold Title/Artist** for Song Details, and **Hold Next/Prev** for `2×` / `0.5×` playback speed.
- **Sleep Timer Pill & Smart Output Caption** — Live countdown pill (`MM:SS` / `End of track`) and output device readout enriched with active sample rate (e.g. `Galaxy Buds • 48 kHz` / `USB DAC • 96 kHz`).

### Direct Playable Downloads (`Music/Verse/Downloaded`)
- **Playable Anywhere** — Auto-exports completed downloads as standard `.flac` / `.m4a` / `.opus` files with embedded cover art, tags, and lyrics straight into `Music/Verse/Downloaded`, removes the internal Media3 cache copy, and plays directly from the exported file.
- **Smart Auto-Export Filters** — Choose **All downloads** or **Lossless (FLAC) only**, plus folder organization: **Flat**, **By artist**, or **By playlist**.
- **Batch & Collection Export** — Export entire playlists or albums directly from their `•••` menu, track progress via the top-bar download ring & sheet, and spot local files immediately with the **`Saved ✓`** badge.

### Multi-Provider & Quota Control
- **Rotate Source Providers (Default ON)** — Sequential round-robin rotation across non-YouTube audio modules to preserve daily quotas.
- **Provider-First Playback** — Streams from configured audio providers before falling back to YouTube.
- **Quick Provider Switch** — Long-press the `FLAC` / quality badge on the player to jump straight to the next active provider.
- **Per-Module HTTPS Host Toggle** — Optional *Allow all external HTTPS hosts* switch for web modules that serve rotating CDN domains, while keeping local/LAN/secret URL guards enforced.

### Verse Hub & Polish
- **Sonic Reveal Launch Intro** — Pure dark OLED splash and tracked `VERSE` wordmark reveal using the Verse play-wave mark.
- **Mini Player Hairline Progress** — Subtle `2.dp` live progress line along the collapsed mini player.
- **Provider Health Monitor** — Live session success/failure counts (`✓ / ✕`), last result label, Reset, and 1-tap temporary pause per provider.
- **Verse Tools** — One-tap **Scan Music/Verse** (repairs database entries if local files are deleted externally) and **JSON Backup / Restore** for Verse, BitChord, gesture, provider, and export settings.

---

## Installation

1. Open the [**Latest Release**](https://github.com/Senrei-EX/Verse/releases/latest) on your Android device.
2. Download **`Verse-<version>-arm64.apk`** (signed `arm64-v8a` FOSS build).
3. Install the APK and allow installation from unknown sources if prompted.
4. Launch **Verse** and enjoy.

> [!NOTE]
> `Verse` is built specifically for modern 64-bit (`arm64-v8a`) Android devices with dark OLED One UI styling in mind.

---

## Building

Signed `arm64-v8a` release APKs are built automatically on **GitHub Actions** ([`verse-build.yml`](.github/workflows/verse-build.yml)) whenever a `v*` tag is pushed.

To build locally with JDK 21 and the Android SDK:

```bash
./gradlew :app:assembleFossArm64Release
```

---

## Credits & License

Verse is a personal fork licensed under the **GNU General Public License v3.0 ([GPL-3.0](LICENSE))**.

| Project | Role |
| --- | --- |
| [**realidkroo/Mochy-Music**](https://github.com/realidkroo/Mochy-Music) | Base application framework, lyrics engine, module system & Flagship player UX (GPL-3.0) |
| [**TeamBitChord/BitChord**](https://github.com/TeamBitChord/BitChord) | BitChord Now Playing aesthetic, artwork mesh backdrop, vector glyphs & direct download design (GPL-3.0) |
| [**Monochrome**](https://github.com/monochrome-music/monochrome) | Lossless FLAC audio module |
| [**InnerTubeX**](https://github.com/MetrolistGroup/innertubex) | YouTube stream extraction |
| [**LRCLib**](https://github.com/tranxuanthang/lrclib) · [**Better Lyrics**](https://github.com/better-lyrics/api) · [**LyricsPlus**](https://github.com/ibratabian17/LyricsPlus) | Synced lyrics providers |
| [**AutoEq**](https://autoeq.app) | Equalizer presets database |

> [!WARNING]
> Accessing third-party streaming services through unofficial clients may violate their Terms of Service. Use at your own risk.
