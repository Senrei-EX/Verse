# Verse

Verse is an Android music player, built as a fork of
[Mochy-Music](https://github.com/realidkroo/Mochy-Music) with ideas and UI
inspiration from BitChord.

Verse is not an official Mochy or BitChord release, and it is not affiliated
with either project. The original app is available at
[Mochy-Music](https://github.com/realidkroo/Mochy-Music).

## Why this fork exists

Verse exists to keep listening and downloading in one app. In upstream
Mochy, downloads stay inside the app, and a local file downloaded elsewhere
is not mapped to the same catalog track, so going offline can mean
downloading the same song twice. Verse changes that workflow and adds
player and lyrics behavior on top of the upstream base.

## What Verse changes

- Rebrand to Verse, with its own name, icon, and signed arm64 CI builds.
- Music/Verse/Downloaded export, so downloaded songs can live as real files
  in user-chosen folders.
- BitChord-style player UI, including cover morph, animated interlude lyric
  dots, 2-line solid/dim lyrics, and a BitChord Studio Editor.
- Flagship lyrics controls, lyrics offset sync, and responsive long-press
  actions, including long-press to move to the next provider.
- Verse tab icon, Verse Hub quick toggles, BitChord as the default style,
  and an OLED preset.
- BitChord-style download manager.
- Rotate source providers, per-module HTTPS host toggle, direct provider
  playback by default, and an offline StreamInfo provider fix.

Everything else — streaming, modules, lyrics providers, local library, USB
DAC support, and the rest of the player — comes from upstream Mochy-Music.

## Install

1. Download the latest APK from
   [Releases](https://github.com/Senrei-EX/Verse/releases).
2. Allow installs from the browser or file manager when Android asks.
3. Open Verse and follow the setup.

Only download Verse from this repository's Releases page. An APK forwarded
through a random channel or a "mod" site is not a build of this project.

## Sign-in

Sign-in is optional. Search, playback, lyrics, and downloads work without an
account. Signing in is only for syncing a YouTube Music library, importing
playlists, and Discord status. Verse opens the service's real login page and
keeps the session token on the device; passwords are not saved.

> **Warning:** using Verse to access YouTube Music may violate YouTube's
> Terms of Service. Use is at the user's own risk, and account consequences
> are the user's responsibility.

## Build

Verse builds with GitHub Actions; see `.github/workflows` for the exact
pipeline. Locally it is a standard Gradle Android project:

```bash
./gradlew assembleArm64FossRelease
```

## Credits

Verse stands on other projects' work:

- [Mochy-Music](https://github.com/realidkroo/Mochy-Music) — the upstream
  project this fork is based on.
- BitChord — player UI and download-manager inspiration.
- The projects Mochy itself credits, including Vivi-music, Metrolist,
  ArchiveTune, Monochrome, InnerTubeX, and the lyrics APIs (SimpMusic,
  LRCLib, lrc.red, LyricsPlus, Better Lyrics API, Unison Lyrics).

## License

GPL-3.0, same as upstream. See [LICENSE](LICENSE).
