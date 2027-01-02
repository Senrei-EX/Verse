<div align="center">

<img src="assets/verse-logo.svg" width="96" height="96" alt="Verse logo" />

# Verse

**A personal, open-source Android music player UI focused on clean OLED aesthetics, synced lyrics, customizable gestures, and local library management.**

<p>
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
  <a href="#building">Building</a> ·
  <a href="#credits--license">Credits &amp; License</a> ·
  <a href="#disclaimer">Disclaimer</a>
</p>

</div>

---

## Features

### Player Aesthetics & Gestures
- **BitChord-Inspired Layout** — Full-bleed dissolving artwork or floating rounded card, 6×6 seam-locked artwork mesh backdrop, vibrant chrome blending, live system volume slider, and 1-tap **Night / Pure OLED** preset.
- **Smooth Cover Morph Pages** — Seamless cover morphing into both **Fullscreen Lyrics** (`BitChordLyricsPage`) and **Queue** (`BitChordQueuePage`), with bottom-right action buttons and scroll-to-hide fullscreen mode.
- **Customizable Gestures** — Configurable **Swipe Up** action (*Lyrics / Queue / Stream Info / Off*) with a rising hint pill, **Double-Tap Cover** (*Like + Heart Burst / Play-Pause / Off*), **Long-Press Cover** for the Studio Editor, **Hold Title/Artist** for Song Details, and **Hold Next/Prev** for `2×` / `0.5×` playback speed.
- **Sleep Timer Pill & Output Readout** — Live countdown pill (`MM:SS` / `End of track`) and active audio output readout with sample rate (e.g. `Bluetooth • 48 kHz` / `USB DAC • 96 kHz`).

### Synced Lyrics & Translation
- **2-Line Synced Lyrics & Interlude Dots** — Solid active line over a softly dimmed next line, animated 3-dot intro/interlude indicators, and lyrics timing offset support.
- **Bring-Your-Own-Key (BYOK) AI Translation** — Simple OpenAI-compatible translation support for **OpenRouter**, **OpenAI**, **Google Gemini**, or any custom **OpenAI-compatible endpoint**, plus a free fallback option. Includes meaning, transcription, and romanization modes with custom user instructions.

### Local Library & Polish
- **Local Library Management** — Organize local audio files under `Music/Verse` with database integrity scanning (`Scan Music/Verse`) and clear local file badges.
- **Sonic Reveal Launch Intro** — Pure dark OLED splash and tracked `VERSE` wordmark reveal built around the Verse play-wave mark.
- **120Hz Adaptive Refresh Rate** — High-refresh-rate frame pacing across scrolling, lyrics glow, cover morph transitions, and the launch intro on 120Hz Android 15+ devices.
- **Mini Player Progress & Settings Backup** — Subtle `2.dp` live progress hairline on the collapsed mini player and JSON backup/restore for personal UI, gesture, and player preferences.

---

## Building

This repository includes a GitHub Actions workflow ([`verse-build.yml`](.github/workflows/verse-build.yml)) to compile personal `arm64-v8a` builds.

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
| [**TeamBitChord/BitChord**](https://github.com/TeamBitChord/BitChord) | BitChord-inspired Now Playing aesthetic, artwork mesh backdrop & vector glyphs (GPL-3.0) |
| [**vivizzz007/vivi-music**](https://github.com/vivizzz007/vivi-music) · [**mostafaalagamy/Metrolist**](https://github.com/mostafaalagamy/Metrolist) | Upstream open-source music player foundations (GPL-3.0) |
| [**LRCLib**](https://github.com/tranxuanthang/lrclib) · [**Better Lyrics**](https://github.com/better-lyrics/api) · [**LyricsPlus**](https://github.com/ibratabian17/LyricsPlus) | Synced lyrics providers |
| [**AutoEq**](https://autoeq.app) | Equalizer presets database |

---

## Disclaimer

Verse is a personal, educational open-source Android music player UI project distributed under the GPL-3.0 license.

- Verse **does not** host, store, provide, or distribute any copyrighted music, audio streams, or media files.
- All translation and optional third-party integrations operate strictly with user-provided API keys, local files, or user-configured extensions.
- Users are solely responsible for complying with applicable copyright laws and the Terms of Service of any external services they choose to connect.
