# VEA Control Center v2 — Implementation Log

Status of the v2 rollout (phases 0–7). Spec: `docs/V2_SPEC.md`.

## Toolchain
- Version catalog `gradle/libs.versions.toml`; AGP 8.10.1, Kotlin 2.1.20, KSP, Hilt 2.56.2, Room 2.6.1, kotlinx.serialization, WorkManager, Biometric.
- versionName **2.0.0** (versionCode 2). App label **VEA Control Center**.

## Architecture decisions (deviations, deliberate)
- **Single-module `:app` with clean packages** instead of physical Gradle modules. Rationale: keep the working app building while applying Hilt/Room/DI; modular split deferred until features are stable. Packages already mirror the intended modules (`core/*`, `data`, `ui`, `work`, `di`).
- **`ProfileRepository` stays sync API** (`load()/save()`), now backed by Room with a one-time legacy migrator. Reactive `observe()` added for future screens.
- **Onboarding wizard** is delivered as: server editor (password **or** SSH key) + **Detect bot** discovery + existing fingerprint pin dialog, rather than a separate 4-screen wizard. Covers the ECONNREFUSED cause (auto socket detection).
- **Bot tab** keeps the bot console (chat-style feed upgrade is a follow-up); **Kontrol lanjutan** is regrouped into 4 sections with search.
- **Tools tab** = RemoteHost (shell + eval). Management actions reachable from Beranda → Servers → Management.
- **HealthProbe default is a no-op** (returns funded only if the profile exists) to avoid false "down" alarms until a real SSH banner probe is wired. Notification plumbing (channel, worker, HiltWorkerFactory) is in place.

## What each phase delivered
| Phase | Delivered |
|-------|-----------|
| 0 | version catalog, Hilt (VeaApp, modules), Room (ServerProfile/HostKeyPin/ActionHistory/Snippet + DAOs + LegacyProfileMigrator), `core:common` AppError + ErrorMapper, kotlinx.serialization config codec |
| 1 | `SessionManager` (one persistent SSH, ConnectionState, backoff reconnect, multiplex), `ConnectionBar` in top bar, Console/Remote VMs use shared session |
| 2 | SSH key auth (SshAuth + sshj loadKeys), `BotDiscovery` (read-only probe + scored parser, tested), **Detect bot** in servers, fingerprint pin dialog |
| 3 | 4 task tabs (Beranda/Bot/Log/Alat), top-bar server switcher + settings gear, ConnectionBar |
| 4 | Kontrol lanjutan regrouped into 4 sections + search + grouped picker |
| 5 | Logs (sources, query, level filter, auto-scroll) + Alat (shell/eval with ANSI-stripped output) |
| 6 | `ConfirmSheet` (typed confirmation for Stop = "STOP"), `ActionHistoryRepository` + recording in dashboard bot actions, `BiometricGate` |
| 7 | `HealthCheckWorker` + `HealthNotifier` + WorkManager/Hilt wiring + POST_NOTIFICATIONS, R8/shrink on release, signed APK |

## Tests
- `./gradlew :app:testDebugUnitTest` — green (ANSI, JSON codec, validator, fingerprints, redaction, tmux, probes, profile config round-trip, legacy parse, BotDiscovery parser, reconnect backoff).
- `./gradlew :app:assembleRelease` — R8, signed; `apksigner verify` OK.

## Known follow-ups (not blocking release)
- Bot tab chat feed (ChatBubble/MessageComposer) and multi-select broadcast UI.
- Real SSH banner HealthProbe; widget/Quick Settings tile (FR-14).
- Full strings.xml externalisation (Indonesian inline today).
- Physical Gradle module split.
- Biometric gate wired into ConfirmSheet at call sites (component + gate exist).
