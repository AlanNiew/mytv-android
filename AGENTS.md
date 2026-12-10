# AGENTS.md

Workspace instructions for OpenCode agents working on **mytv-android** (我的电视) — a native Android
IPTV/video player app. Primary docs: `README.md`, `CLAUDE.md`, `PROJECT_GUIDE.md` (product/UX detail);
this file captures build/tooling facts and conventions that are easy to get wrong. Style source of truth
is `.editorconfig`.

## What this repo is

Single-module Gradle Android app (Kotlin + Jetpack Compose) for Android 5.0+ (minSdk 21,
compile/target 34). One codebase serves Android TV (Leanback/D-Pad), mobile, and tablet. Built-in HTTP
server on port `10481` serves a web UI (`res/raw/index.html`) for remote settings.

- Package root / namespace / applicationId: `top.yogiczy.mytv`, source under `app/src/main/java/`.
- Gradle wrapper pins **Gradle 8.11.1** (distribution URL points at a Tencent Cloud mirror), AGP
  8.10.1, Kotlin 2.0.0, Compose compiler plugin, kotlinx.serialization plugin. JVM target `1.8`.
- Gradle cache may be redirected to a local `.zcode/gradle-home/` via `GRADLE_USER_HOME` — leave it alone.

## Modules — read before assuming multi-module

`settings.gradle.kts` includes **only `:app`**. Sibling dirs `core/`, `mobile/`, `tv/`, `allinone/`,
`ijkplayer-java/` contain **only stale `build/` output** — not Gradle modules, no source. Do not add
them to `settings.gradle.kts` or import from them. All source lives under `app/`.

## Build & verification commands (verified)

CI (`.github/workflows/check.yml`, Zulu JDK 17) runs, in order: `./gradlew testDebugUnitTest` →
`./gradlew lintDebug` → `./gradlew assembleDebug`. **JDK 17 required.** Unit tests run on JVM (no
device). There is **no ktlint plugin / `ktlintCheck` task** — rely on `.editorconfig` + `lintDebug`.

```bash
./gradlew assembleDebug                 # debug APK (what CI runs)
./gradlew testDebugUnitTest             # all JVM unit tests
./gradlew testDebugUnitTest --tests "top.yogiczy.mytv.data.repositories.iptv.parser.*"  # one package
./gradlew lintDebug
./gradlew assembleRelease               # release APK (needs signing config)
./gradlew bundleRelease                 # AAB
./gradlew installDebug                  # install on connected device/emulator
./gradlew clean
```

- Local `local.properties` sets `sdk.dir` to `D:\Programing\devEnvironment\Android\Sdk` (machine-specific,
  gitignored).
- `app/build.gradle.kts` sets `unitTests.isReturnDefaultValues = true` — unmocked `android.*` (e.g.
  `Log`) returns defaults instead of throwing, so pure parsers are safe to unit-test.
- Release: `isMinifyEnabled` + `isShrinkResources` on (R8 strips reflective/serialized APIs — add keep
  rules to `app/proguard-rules.pro`). Signing resolution: env vars first (`KEYSTORE`,
  `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), then `key.properties`, then `keystore.jks`.
  Version from `VERSION_CODE`/`VERSION_NAME` env (fallback 1 / "2.0.0"); CI release is triggered by tag
  `v*.*.*` and injects version from the tag + GitHub run number. Never commit real keystore material.

## Entry points & navigation

- `MyTVApplication.kt` — `Application`; `AppGlobal.kt`, `UnsafeTrustManager.kt` at package root.
- `activities/MainActivity.kt` detects device type → `LeanbackActivity` (TV, landscape, D-Pad),
  `MobileActivity` (phone, portrait), or `PadActivity` (tablet, landscape). `LeanbackActivity` is the
  launcher/LEANBACK_LAUNCHER entry. `BootReceiver.kt` handles boot autostart.
- `ui/LeanbackApp.kt` is the top-level Compose host.

## Architecture (MVVM, manual DI — no Hilt)

- `data/entities` — models (Iptv, Epg, MusicPlaylist, MusicTrack, …).
- `data/repositories` — `iptv/` (+`iptv/parser`: M3U/TVBox/Default), `epg/` (+`epg/fetcher`, pure-Kotlin
  `EpgXmlParser`/`EpgTimeParser`), `git/` (+`git/parser`: Gitee only — update channel is Gitee, GitHub
  proxy `mirror.ghproxy.com` was removed as unreachable; `GiteeGitReleaseParser` prefers the `.apk`
  asset over upload order, so keep tests when changing), `music/` (live-source admin proxy at
  `http://106.15.25.251:15002/api/music/*`: `GET /playlists`, `GET /playlist`, `GET /search`,
  `GET /play`, `GET /lyrics`; per-endpoint bodies, no unified `code` envelope),
  `config/` (`RemoteConfigRepository` + `RemoteConfig`: fetches Gitee-hosted JSON), `FileCacheRepository`.
  `data/utils/Constants.kt` — default source URLs/constants.
- `ui/screens/leanback/` — `main/`, `panel/`, `classicpanel/`, `quickpanel/`, `settings/`, `video/`,
  `music/`, `monitor/`, `toast/`, `update/`, each with a `components/` subpackage. `ui/theme/` has
  `LeanbackTheme`/`MobileTheme`/`PadTheme`. `ui/utils/SP.kt` wraps SharedPreferences;
  `ui/utils/HttpServer.kt` hosts the remote settings web UI (`SERVER_PORT = 10481`).
- Data flow: Repository → ViewModel (`StateFlow`) → Compose `collectAsState()`; UI events call back into
  ViewModel. Expose state as `StateFlow`/`Flow`.

### Hard-won conventions (verify before changing)

- **Centralized HTTP client:** always use `data/OkHttpClientProvider.kt` (`OkHttpClientProvider.client`,
  15s connect / 30s read-write). Do not construct ad-hoc `OkHttpClient` instances in repositories/fetchers.
- **Serialization:** kotlinx.serialization (`@Serializable`); the plugin is applied. Don't add Gson/Moshi.
- **Player:** Media3 ExoPlayer in `ui/screens/leanback/video/player/Media3VideoPlayer.kt`; HLS + RTSP.
  Multi-line auto-switch + retry-on-failure is core — preserve it. `setWakeMode(C.WAKE_MODE_NETWORK)`
  requires `android.permission.WAKE_LOCK` in `AndroidManifest.xml`; `ManifestWakeLockPermissionTest`
  guards this invariant — if you touch wake mode/manifest, run that test.
- **Music player:** separate audio-only ExoPlayer in `ui/screens/leanback/music/MusicPlayerState.kt`,
  owned by `MainContent` so playback survives closing the music screen. `MusicRepository.getPlayUrl`
  hits `GET /api/music/play?id=&level=` per song (NetEase CDN links expire — never cache/reuse).
  Auto-advance and skip-on-error across the playlist; `failSkipCount` guards against infinite skip
  loops. The playlist list is **backend-managed**: `GET /api/music/playlists` returns the user's
  `/admin/music` table (order, enabled, names), so do NOT hardcode chart ids or reintroduce
  `Constants.MUSIC_DEFAULT_PLAYLIST_IDS` / `SP.musicPlaylistIds` / `musicPlaylistIds` in the remote
  config. `music_id` arrives as a JSON number, so `MusicTrack.musicId` uses
  `FlexibleStringSerializer` (string/number tolerant) — do not replace it with a plain `String`.
  `MusicPlaylist` accepts both `coverUrl` (list-style) and `coverImgUrl` (detail-style); keep the
  computed `coverUrl` accessor when changing that entity.
  Lyrics: search/detail responses carry an empty `lyrics` field — `MusicRepository.getLyrics` must
  call `GET /api/music/lyrics?id=` separately; `LrcParser` (pure Kotlin) parses standard
  `[mm:ss.xx]` LRC. `MusicPlayerState` re-fetches per song and `MusicLyricsView` scrolls a 5-line
  window with D-Pad focus left on the outer box (up/down still switch tracks).
  Pause/seek must keep position and lyric highlight current (`updatePosition()`); position polling
  is cancelled on pause. Video resume is guarded by `shouldResumePlayProvider` so returning to the
  app never produces two audio sources.
- **Dynamic source URLs:** defaults are overridable by a Gitee-hosted JSON file
  (`Constants.REMOTE_CONFIG_URL`, template `mytv-config.json` at repo root). Current built-in defaults:
  live-source (IPTV/EPG/music) on `http://106.15.25.251:15002`; music endpoints use `/api/music/*`.
  Port `18085` (direct netMusic) has no public entry and must not be used. Keep the Gitee template in
  sync with `Constants` — a stale remote file silently overrides the built-in addresses on every app
  start. Playlist IDs are NOT part of this file: they live in the backend `/admin/music` table and
  are fetched via `GET /api/music/playlists`.
  `MyTVApplication.onCreate`
  fetches it in a background `appScope` coroutine and calls `SP.applyRemoteConfig(...)`; failures fall
  back to `Constants` silently. Resolution priority in `ui/utils/SP.kt`: non-blank user-set value (remote
  settings page / `SP.*Url` setter; blank means "unset") > remote config > built-in `Constants` value.
  When adding a new dynamically configurable URL, add it to `RemoteConfig`, `SP.RemoteOverrides`,
  `applyRemoteConfig`, the three `SP` getters/setters, and `AllSettings` + web UI if remote-settable.
- **TV focus/D-Pad:** every interactive element must stay remote-navigable (focusable, OK-key handling).
- **Coding style (`.editorconfig`):** 4-space indent, LF, UTF-8, trim trailing whitespace, final newline;
  Markdown exempt from trailing-whitespace trimming. YAML uses 2-space indent.

## Sensitive areas — read before changing

- `app/build.gradle.kts` — signing/minify/shrink, SDK/target/NDK ABIs (`armeabi-v7a`, `arm64-v8a`,
  `x86_64`), version injection.
- `app/proguard-rules.pro` — near-empty; add keep rules for reflective/serialized APIs R8 would strip.
- `data/repositories/iptv/parser` and `git/parser` — subscription-source parsing; a bad parser can crash
  on unknown formats (CHANGELOG 1.4.0 fix).
- `app/src/main/AndroidManifest.xml` — WAKE_LOCK permission (flaky startup crash regression), activity
  exports/intent-filters, FileProvider.
- `ui/utils/HttpServer.kt` + `res/raw/index.html` — remote settings UI. The web assets are bundled locally
  (`res/raw/index_css.css`, `index_js.js`) — no external CDN needed; README's jsdelivr note is stale.
  `AllSettings` (GET/POST `/api/settings`) is `@Serializable` — any new field must be added to both the
  data class and `index.html`'s form, and the POST handler must call the `SP` setter so the `*_USER_SET`
  flag is written.
- User-visible strings live in `res/values/strings.xml` (i18n extraction done in commit 7e07f45) — add new
  UI text there rather than hardcoding.
