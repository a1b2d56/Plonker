# Plonker

A YouTube Music client for Android, with Android TV and Wear OS companions.

Plonker is a fork of [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh and its contributors, and stays under the same licence.

> Plonker is not affiliated with, endorsed by, or connected to YouTube or Google in any way. Use it at your own discretion.

## Layout

| Folder | What it is |
|---|---|
| `app/` | The phone app |
| `shared/`, `sharedUi/` | Code and Compose UI shared between the apps |
| `tv/` | Android TV app ([notes](tv/README.md)) |
| `wearos/` | Wear OS app ([notes](wearos/README.md)) |
| `native/` | C++ audio analysis, mixing and FFmpeg glue |
| `backend/` | Listen Together party server ([notes](backend/README.md)) |
| `web/` | Web player and its browser extension ([notes](web/README.md)) |
| `site/` | Project website source and [build instructions](site/README.md) |
| `docs/` | Technical notes, and the website's home, privacy and terms pages ([a1b2d56.github.io/Plonker](https://a1b2d56.github.io/Plonker/)) |

## Building

Requires JDK 17 and the Android SDK.

```bash
./gradlew :app:assembleDevDebug
```

For a signed release build, copy `keystore.properties.example` to `keystore.properties`, fill it in, then:

```bash
./gradlew :app:assembleProdRelease
```

Tests:

```bash
./gradlew :sharedUi:jvmTest :app:testDevDebugUnitTest
```

## Credits

Plonker is forked from [BitChord](https://github.com/kushagrasinghx/BitChord) and builds on work from these open-source projects:

- [BitChord](https://github.com/kushagrasinghx/BitChord) (GPL-3.0) — upstream base, Android/TV apps, and core playback
- [Auris](https://github.com/OreoMuncher45/Auris) (GPL-3.0) — JamesDSP integration, Flow, and Hi-Res source matching
- [UMtify](https://github.com/UjjalMallik/UMtify) (GPL-3.0) — reference for the Qobuz and NetEase catalogue integrations
- [Mochy-Music](https://github.com/realidkroo/Mochy-Music) (GPL-3.0) — Monochrome Conductor v2 and turnstile session support
- [LastWave](https://github.com/Clash-Projects/LastWave-Native) (GPL-3.0) — NetEase lyrics, ColorOS lock-screen lyrics, seek wave, and gestures
- [ArchiveTune](https://github.com/rukamori/ArchiveTune) (GPL-3.0) — playlist tags, player UI refinements, and screen saver mode
- [Echo Music](https://github.com/EchoMusicApp/Echo-Music) (GPL-3.0) — liquid glass navigation and media server auth patterns
- [Backdrop](https://github.com/Kyant0/backdrop) (Apache-2.0), [liquid_glass_easy](https://pub.dev/packages/liquid_glass_easy) (MIT), and SpotiFLAC (MIT) — AGSL glass shaders, pill spring physics, and shader warmup
- [JamesDSP](https://github.com/james34602/JamesDSPManager) & [RootlessJamesDSP](https://github.com/ThePBone/RootlessJamesDSP) — native DSP engine and preset/impulse toolbox
- [Orchard](https://github.com/SFG5453/Orchard) & AutoMix (AGPL-3.0) — smart transitions and on-device beat/vocal analysis
- [Mornye](https://github.com/mornyeapp/Mornye) (LGPL-3.0) — USB and bit-perfect audio transport
- [AutoEq](https://github.com/jaakkopasanen/AutoEq), [SongRec / Vibra](https://github.com/marin-m/SongRec), [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), and Convx — headphone curves, acoustic fingerprinting, and module utilities

## Licence

GPL-3.0. See [LICENSE](LICENSE). Third-party code under `native/third_party/`, `app/src/main/cpp/`, and `web/app/src/playback/automix/` carries its own licence files.
