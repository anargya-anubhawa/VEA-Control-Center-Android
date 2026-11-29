# Session notes — VEA Control Center (resume here)

Last updated: 2026-11-25 (end of day). Next session: continue UI completion per PRD2.

## Toolchain

Set the JDK and Android SDK paths used on your machine:

```bash
export JAVA_HOME=/path/to/jdk-21
export ANDROID_SDK_ROOT=/path/to/android-sdk
export ANDROID_HOME=/path/to/android-sdk
export PATH=$ANDROID_SDK_ROOT/platform-tools:$PATH
cd <this repository>
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

- SDK at `.../sdk` (platforms android-35, build-tools 34/35/36/37), `local.properties` points there.
- JDK 21 works with AGP 8.10.1 (system JDK 25 does not; don't use it).
- Gradle wrapper 8.11.1 committed; `./gradlew` works with correct JAVA_HOME.

## State: BUILD + TESTS GREEN

- `./gradlew :app:assembleDebug` → BUILD SUCCESSFUL, APK ~25MB
- `./gradlew :app:testDebugUnitTest` → **57 tests, 0 failures**
- Last device install succeeded earlier; device disconnected (USB unplugged) at end of session.

## Test server (user's real VPS)

> Deployment-specific values are deliberately **not** recorded in this repository.
> Fill in your own host, port, user and host-key fingerprints in your private notes.
> Never commit real VPS addresses, SSH ports, usernames or host-key fingerprints.

- `ssh -p <port> <user>@<your-vps-host>` (password held by the operator, never stored)
- tmux session: `<tmux-session>`; console socket: `/tmp/vea-console.sock`
- Host key fingerprints: record them privately and compare before pinning.
- VEA bot source (reference for the control protocol): the bot repository
  (`lib/control-server.js` / `lib/control-ext.js`).
  - Control protocol = newline-delimited JSON RPC on the unix socket.

## Verified on device (real bot)

- SSH connect + host-key pin + password auth OK
- VEA JSON console: status/targets/hello/log stream OK
- RPC `send` delivered a message to a group OK
- Bug fixed: host key fingerprint now uses SSH wire encoding (was X.509 -> never matched)
- Bug fixed: Base64 profile load crash; navbar truncation; card action wrap; X25519 provider

## DONE in this session (PRD2 UI rework — compiles & tested)

New files:
- `core/designsystem/Theme.kt` — PRD2 color tokens, Inter/JetBrains Mono, dark+light
- `core/designsystem/Components.kt` — VeaPanel, StatusPill, SectionHeader, MetricTile, KeyValueRow, VeaTone
- `core/system/SystemMetrics.kt` + `SystemProbeRepository.kt` — real Linux metrics (CPU/RAM/disk/uptime/OS/host/IP), null when unavailable
- `data/AppSettings.kt` — DataStore preferences (theme, fonts, auto-scroll, intervals, timeout, keep-awake, default server)
- `data/TrackedApplication.kt` + `ApplicationRepository.kt` — multi-app per server
- `core/ssh/ExecUtil.kt` — bounded exec collection
- `ui/AppShell.kt` — PRD2 nav: Dashboard / Servers / Applications / Console / Settings
- `ui/DashboardScreen.kt` + `DashboardViewModel.kt`
- `ui/ServersScreen.kt` (rewrite) + `ui/ServerEditorScreen.kt`
- `ui/ApplicationsScreen.kt` + `ui/ApplicationEditorScreen.kt`
- `ui/SettingsScreen.kt` + `AppSettingsViewModel.kt`
- `ui/ServerSessionViewModel.kt` — shared profiles/apps/active server/credentials
- `ui/ConsoleHost.kt`, `ui/DetailHosts.kt` (LogsHost, ManagementHost)
- `ui/LogsViewModel.kt` (rewrite: sources tmux/file/journal/custom, levels) + `ui/LogsScreen.kt` (rewrite)
- `RouteContent.kt`, `MainActivity.kt` (rewritten as shell host)
- `res/font/inter.ttf`, `res/font/jetbrains_mono.ttf` (+ `licenses/OFL_*.txt`)
- tests: `SystemProbeTest`, `VeaJsonCodecTest`, `SshFingerprintTest`, `RedactionTest`, etc.

## DONE this session (UI completion pass — builds + tests green)

- Detail nav: AppShell top bar shows a real back arrow on `detail/*` routes (popBackStack),
  bottom bar hidden on detail routes; navigationIcon/title wired.
- Servers: per-row `Open console` / `Logs` / `Management` buttons (FlowRow); Test SSH no longer
  auto-jumps to console; actions wired through `navigateTab`/`openDetail`.
- Applications: `Start` / `Stop` buttons added (destructive verbs confirm), per-row status text
  (was a single shared banner — now scoped to the app), fixed wrong adapter field for Check.
- Console: command history via ↑/↓ on the input field (DPAD/IME), connection state chips
  (Not connected/Connecting/Connected/Failed + Control console/Byte bridge), honours saved
  terminal font size + mono toggle (was fixed Monospace).
- Dashboard: "Go to Servers"/"Switch server" now navigate; keep-screen-awake applied via
  `FLAG_KEEP_SCREEN_ON` in MainActivity (DisposableEffect on the setting).
- Build: `./gradlew :app:assembleDebug :app:testDebugUnitTest` → BUILD SUCCESSFUL, 57 tests, 0 failures.

## Device QA DONE (a physical device, Android 15) — full E2E pass

Verified on a physical Android phone against a real VPS (Ubuntu 24.04):
- Dashboard: live SSH connect → real CPU/RAM/disk/uptime/OS/kernel/IP (no mock data).
- Servers: card with Active pill, host-key pinned; Edit/Test SSH/Review pin/Open console/Logs/Management.
- Management detail: back arrow + hidden bottom bar (real popBackStack), independent status rows,
  SSH=OK, console/tmux/process/WhatsApp correctly "? not configured" (never inferred).
- Console: connected to VEA JSON socket; chips Connected/Control console/Socket open; status
  (bot=VEA, tabs, ram, up); chat targets from bot; **live send delivered** (`you › …`).
- Applications, Settings: render correct.
- Fix: Console action row overflowed off-screen on narrow devices → wrapped in FlowRow (Copy now row 2).

## TODO next session (in priority order)

1. **Logs live test** — needs a saved password to exercise tmux/file/journal/custom sources.
2. **Dashboard auto-refresh** — loads on active-profile change + manual Refresh.
3. **Logs** — ANSI colour stripping is basic; consider proper parser.
4. **Light theme** — scheme exists; verify contrast on device.
5. SSH private-key auth (PRD §10 next stage) if requested.

## Emulator notes (if physical phone unavailable)

- `-gpu swiftshader_indirect`/`off`/`guest` segfault (host Mesa/Vulkan crash). Use `-gpu angle_indirect`.
- Boots headless in ~100s. Use `uiautomator dump` for exact tap bounds (screenshot scale ≠ tap coords).
- Stop stale Gradle daemons (`./gradlew --stop`) to free RAM before launching.

## Known limitations (unchanged)

- Integration test harness `scripts/ssh-integration-test.sh` needs rootless podman + sshpass.
- `vps/socket-proxy.js` byte bridge still exists for non-VEA bots; VEA uses VEA_JSON transport.
- No foreground service (deferred per Phase 7 rationale).

## v2 — Bot control surface (DONE, verified live)

Extended the VEA control socket with 29 commands (bot: lib/control-ext.js, wired into
control-server.js), surfaced in the app as **Servers → Bot control** (detail/control).

Bot RPC types: media, presence, group-list/-info/-alias/-rename/-description/-invite/
-add/-remove/-promote/-demote/-announce/-settings/-leave, owner-list/-add/-remove,
access-get/-set, settings-get/-set, schedule-list/-add/-delete, stats, system-info,
session-info/-logout. Tests: bot `node test/control-ext.mjs` 10/10.

App files: core/console/VeaJsonConsole.kt (typed calls), ui/BotControlViewModel.kt,
ui/BotControlScreen.kt (tabs: Groups/Owners/Access/Settings/Schedule/Stats),
Console media picker (ConsoleHost picks file → base64 → console `media`).

Release: app/build.gradle.kts signing+minify+shrink, versionCode 2 / 1.0.0,
keystore/release.jks (gitignored), proguard-rules.pro. Release APK ~5.3MB signed V2.

Verified on phone (physical device) against real VPS bot:
- Bot control connects, Groups lists real groups w/ aliases; group-info returns full metadata.
- Owners loads ownerNumbers; Settings shows live db.getSettings() (selfMode, regMode, logScope…);
  Stats shows total/unique/event-log + top commands (sa 69, pdf 54, …).
- Deploy note: bot files must be copied to the VPS and the bot restarted for the panel to work.

Remaining (optional): Access tab add/remove whitelist live-test; Schedule create live-test;
send-media live-test; custom adaptive launcher icon (still default Android icon).

## v2.1 — full bot management surface (56 RPC commands)

Expanded control-ext.js from 29 → 56 commands covering essentially all operator
management the bot supports:
- per-group security/data: group-flags / group-set-flags (antilink, antivirtex,
  antinsfw, antibot, antijudol, allowAdminCommands, registered, mute/welcome/goodbye)
- blacklist / notes / filters: list/add/remove (scope = group JID or global)
- registry: reg-list/register/unregister (+ aliases)
- federation: fed-list/create/join/leave
- feature scopes (link): scope-list/create
- banned list: banned-list/add/remove
- event logs: event-logs
- plugins/health: plugin-info (categories, conflicts, load errors)
- update-check (read-only), restart

App BotControlScreen now has 15 tabs: Groups, Security, Registry, Notes, Filters,
Blacklist, Owners, Access, Banned, Federation, Settings, Schedule, Stats, Plugins, Log.
Bot tests: control-ext.mjs 17/17.

DEPLOY: the VPS must receive the updated lib/control-ext.js (the earlier deploy only had
29 commands; new tabs show "unknown request: group-flags" until redeployed + bot restart).
Debug+release builds green.

## v2.2 — .env editor + settings dropdowns + UI audit (59 RPC commands)

Bot (control-ext.js, 59 commands, tests 19/19):
- env-list / env-set: read & edit the bot's .env. Secrets (KEY/TOKEN/PASSWORD/SECRET)
  are masked as ******** on read and never overwritten on save unless retyped.
- settings-options: catalog describing each setting as enum (dropdown) / bool (switch) /
  int (ranged) / text, so the panel no longer needs free-text typing for enums.

App (BotControlScreen):
- Settings tab now renders: Switch for bool, option-picker dialog for enum, numeric
  dialog with min/max clamp for int, free-text only for text/jid.
- New "Env" tab: list .env vars (secrets masked), edit value, add new variable.
- UI audit: application action buttons wrapped in FlowRow (no overflow with 5 buttons);
  group-manage dialog fields fillMaxWidth; long group-info JSON in a heightIn+scroll box.

DEPLOY: VPS needs the new lib/control-ext.js (now 59 commands) pulled + bot restart for
Env/Settings-dropdowns and all v2.1 tabs to work. Debug+release builds green (APK ~signed).
Device retest pending (phone was unplugged; emulator running but has no profile).

## v2.5 — polish pass ("gas semua")

1. Adaptive launcher icon (emerald terminal ">_" on graphite) — drawable foreground/background
   + mipmap-anydpi-v26, wired in manifest.
2. Confirmation dialogs for destructive actions: unregister, ban, unban, group remove-member,
   leave-group.
3. Auto-reconnect: BotControlViewModel watches console state, flips to Disconnected + shows a
   Reconnect button (no need to leave the screen).
4. Search fields: Settings tab and Plugins tab filter by key/label/command.
5. Dashboard quick actions: Restart bot / Stop bot with confirm + busy state (via control socket).
6. Selective broadcast: Console Broadcast opens a multi-select of registered groups + sends to
   chosen jids (progress logged).
7. Notes/Filters inline edit (prefill form = upsert); Event log text filter.
8. Tab + search state use rememberSaveable.
9. Global crash logger writes filesDir/last_crash.txt then defers to default handler.
Build: debug+release green, app unit tests pass, bot control-ext 19/19.

INSTALL PENDING: phone unplugged from adb during build. Release APK ready at
app/build/outputs/apk/release/app-release.apk (signed).
