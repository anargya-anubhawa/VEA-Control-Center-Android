# VEA Control Center

A native Android app to control the **VEA WhatsApp bot** on a VPS over SSH — live
terminal, remote JS eval, shell commands, logs, bot control, and management actions —
all from your phone, without exposing any bot port to the internet.

> **Companion app to the VEA bot.** VEA Control Center is the remote front-end for
> **[VEA](https://github.com/anargya-anubhawa/bot-wangsaff)** — a modular WhatsApp bot
> built on Baileys (multi-device). The app does not run a bot itself: it drives one that
> is already running on your server. The two halves talk over the bot's local control
> socket (`lib/control-server.js` + `lib/control-ext.js` in the bot repo), which this app
> reaches **only** through SSH.
>
> | | Repository |
> | --- | --- |
> | **Bot** (Node.js) | [`anargya-anubhawa/bot-wangsaff`](https://github.com/anargya-anubhawa/bot-wangsaff) |
> | **Control Center** (Android, this repo) | `VEA-Control-Center-Android` |

- **Built for VEA, works with others.** Each saved server profile defines its own host,
  credentials, console transport, tmux session, log source, and allowlisted actions —
  so it is not hard-wired to a single bot layout.
- **SSH only.** Android talks to the VPS over SSH. The bot's control socket stays
  local on the server (`/tmp/vea-console.sock` by default); nothing new listens on
  `0.0.0.0`.
- **Kotlin + Jetpack Compose**, Material 3, minSdk 26, target/compile SDK 35.

---

## Table of Contents

- [How it connects to the bot](#how-it-connects-to-the-bot)
- [Screens](#screens)
- [Features](#features)
- [Getting started](#getting-started)
- [Build](#build)
- [Security model](#security-model)
- [Architecture](#architecture)
- [Tests](#tests)
- [Limitations](#limitations)
- [Repository layout](#repository-layout)
- [License](#license)

---

## How it connects to the bot

```
 ┌──────────────────────┐         SSH (port 22 / custom)        ┌────────────────────────┐
 │  VEA Control Center  │ ───────────────────────────────────▶  │  Your VPS              │
 │  (Android)           │                                       │                        │
 │                      │  exec: node -e '<socket bridge>'      │  VEA bot (Node.js)     │
 │  VeaJsonConsole ─────┼──────────────────────────────────────▶│   ├─ control-server.js │
 │  (newline JSON RPC)  │                                       │   ├─ control-ext.js    │
 └──────────────────────┘                                       │   └─ /tmp/vea-console  │
                                                                 │         .sock (local)  │
                                                                 └────────────────────────┘
```

1. The app opens an SSH connection to the VPS with the credentials in your profile.
2. It runs a tiny `node` bridge over an **exec channel** to reach the bot's Unix socket
   (SSH exec cannot open a Unix socket directly).
3. Requests and responses are **newline-delimited JSON RPC**. The bot answers from
   `lib/control-ext.js`; the app types those replies in `VeaJsonConsole`.

Because the socket is local-only, the bot must be running **on the same host** you SSH
into (or reachable from it). Nothing about the bot is exposed to the public internet.

### Bot-side requirements

| Requirement | Where |
| --- | --- |
| `lib/control-server.js` | Starts the local control socket on boot (skipped with `NO_CONSOLE=1`). |
| `lib/control-ext.js` | Implements the extended RPC commands the panel uses (groups, `.env`, settings, …). |
| Socket path | `/tmp/vea-console.sock` by default; override with `CONSOLE_PIPE`. |
| Bot restarted | After deploying an updated `control-ext.js`, restart the bot — otherwise new panels answer `unknown request`. |

If the bot is older than the app, panels simply report `unknown request: <cmd>`; nothing
crashes. Redeploy the bot's `lib/control-ext.js` and restart to pick up the missing
commands.

---

## Screens

Bottom navigation has five tabs:

| Tab | What it does |
|-----|--------------|
| **Dashboard** | Live CPU / RAM / disk / uptime metrics over SSH; quick bot restart/stop. |
| **Servers** | Manage saved servers: add/edit/delete, test SSH, pin host key, jump to Logs / Management / Bot control. |
| **Terminal** | Real interactive PTY shell (like `ssh user@host`). Auto-connects. Ctrl-C / Ctrl-D / Tab / arrows. |
| **Remote** | Run a **shell command** on the VPS, or **eval JS** inside the running bot. |
| **Settings** | Theme, monospace font, font size, auto-scroll, log refresh, timeout, keep-screen-awake, default server. |

Detail screens (reached from **Servers**): **Logs**, **Management**, **Bot control**.

---

## Features

### Terminal (live SSH)
- PTY-backed interactive shell via `Session.allocatePTY` + `startShell` (sshj).
- Auto-connects when the active profile has a saved password — no Connect button.
- Byte-accurate input; output rendered through `AnsiStream`, which drops ANSI/VT
  escapes, honours `\r` line redraw (progress bars/prompts), strips backspaces, and
  decodes UTF-8 across chunk boundaries.
- Line-oriented transcript, **not** a full-screen VT100 emulator (see *Limitations*).

### Remote ops
- **Shell command** — an arbitrary command over a fresh SSH exec channel.
- **Eval JS** — a JS expression evaluated inside the running bot via the control
  socket (`eval` RPC). `await` is supported; the result is JSON-serialised. Requires
  the matching handler in the bot
  ([`lib/control-ext.js`](https://github.com/anargya-anubhawa/bot-wangsaff)).
- Each op opens its own short-lived connection, so one failure never wedges the other.

### Logs
- Polls one of four sources over SSH: `tmux pane`, `log file`, `systemd journal`,
  or a custom command — each validated and quoted, never shell-expanded.
- Filter by text and level, pause/resume, refresh, auto-scroll, copy.
- Polling runs only while the screen is open and stops on dispose.

### Management
- Per-profile **allowlisted actions** only; each is a fixed command line you configure.
- Validator blocks `rm -r`, `mkfs`, `dd of=/dev`, `> /dev`, fork bombs, `sudo`, and
  `tmux kill-session` / `kill-server`. Destructive verbs ask for confirmation.
- Independent status rows: SSH, Console, tmux, bot process, WhatsApp. WhatsApp status
  is only shown from a configured probe command — a running process is never treated as
  "connected".

### Bot control
- Rich control panel over the bot's JSON control socket: groups, owners, access
  (whitelist/registration), settings (typed controls from a catalog), scheduler,
  stats, plugins, event log, `.env` editor, ban list, registrations, federations,
  notes/filters/blacklist.
- Every panel maps to a command in the bot's [`lib/control-ext.js`](https://github.com/anargya-anubhawa/bot-wangsaff)
  (≈60 RPC commands: `group-flags`, `env-list`/`env-set`, `settings-options`,
  `banned-*`, `blacklist-*`, `fed-*`, `plugin-info`, `update-check`, `restart`, …).
- Secrets in the `.env` editor are masked on read and never overwritten unless you
  retype them.

---

## Getting started

1. **Have a running VEA bot** on a VPS you can SSH into.
   See the bot repo: **[anargya-anubhawa/bot-wangsaff](https://github.com/anargya-anubhawa/bot-wangsaff)**.
   Start it (`npm start`), confirm the control socket is up, and make sure
   `lib/control-ext.js` is deployed and the bot restarted.
2. **Build / install this app** (see [Build](#build)).
3. In the app: **Servers → Add**, fill in host, port, username and password, then
   **Test SSH** and **pin the host key**.
4. Set the console transport to **VEA JSON** and the socket path to your bot's socket
   (default `/tmp/vea-console.sock`).
5. Open **Bot control** — the bot's groups, owners and settings should populate.

---

## Build

Open in Android Studio, sync Gradle, then:

```bash
./gradlew :app:assembleDebug          # debug APK
./gradlew :app:testDebugUnitTest      # unit tests
```

Outputs:

| Variant | Path |
| --- | --- |
| Debug | `app/build/outputs/apk/debug/app-debug.apk` |
| Release | `app/build/outputs/apk/release/app-release.apk` |

Toolchain (pinned): Android Gradle Plugin **8.10.1**, Kotlin **2.1.20**, Gradle
**8.11.1**, JDK **17**, SDK platform **35**, Build Tools **35.0.0**.

### Release signing
The keystore is **local only** and never committed. Release builds read the password
from the environment and fail without it:

```bash
. keystore/env.sh          # sets VEA_KEYSTORE_PASS / VEA_KEY_PASS (gitignored)
./gradlew :app:assembleRelease
```

The APK lands at `app/build/outputs/apk/release/app-release.apk`.

The key **entry alias** inside `release.jks` is not hardcoded: it defaults to the
alias that already exists in the keystore and can be overridden with `VEA_KEY_ALIAS`.
The alias itself carries no app identity — `applicationId` plus the signing
certificate do.

> **Build on a native Linux filesystem.** Gradle writes checksum/cache files that are
> not valid on NTFS/exFAT (e.g. an external drive mounted under `/run/media`); the build
> then fails with `Invalid argument` / corrupt `checksums.bin`. Keep the checkout on
> ext4/btrfs (or build from a copy under `$HOME`).

`keystore/`, `*.jks`, `*.env`, and `keystore/env.sh` are gitignored. **Possession of the
signing key lets anyone sign a fake update as this app — keep it out of git.**

### App identity

| Field | Value |
| --- | --- |
| Launcher label | **VEA Control Center** (`@string/app_name`) |
| `applicationId` / `namespace` | `id.anargya.veacontrol` |
| Kotlin package | `id.anargya.veacontrol.*` |
| Gradle root project | `VEA-Control-Center` |

> **Upgrading from the old `id.anargya.gxidremote` build:** the applicationId changed,
> so Android treats this as a **different app**. It cannot be installed over the old one —
> back up your server profiles, uninstall the old build, then install this one. Credentials
> saved under the old app-private storage are not carried over (different app sandbox).

---

## Security model

- **Host keys are always verified.** The first connection reports the observed SHA256
  fingerprint and refuses to authenticate until you pin it; a changed key fails hard.
  Changing the profile host or port clears the pin.
- **Passwords are encrypted** with AES-256-GCM under an Android Keystore key. Disabling
  "remember password" keeps it out of storage entirely.
- **Non-secret profiles** live in an app-private SQLite database; preferences in DataStore.
- **`allowBackup=false`**; database and shared prefs are excluded from backup/transfer.
- **Only `INTERNET` permission.** No exported components beyond the launcher activity.
- **Allowlisted execution.** Management actions and log sources are validated fixed
  command lines, not arbitrary interpolation. (Remote → *Shell* is deliberately arbitrary
  — it is the operator's own VPS shell behind their own SSH credentials.)
- **Treat terminal/log output as untrusted text.**

> Prefer SSH keys for production; password auth is supported for the MVP. Never expose
> the bot's Unix socket or any bridge on `0.0.0.0`.

---

## Architecture

```
app/src/main/java/id/anargya/veacontrol/
├── MainActivity.kt          # app entry, theme, crash logger, shared ViewModels
├── RouteContent.kt          # route → screen + ViewModel binding
├── ui/                      # Compose screens + ViewModels (per feature)
│   ├── AppShell.kt          # nav shell (top bar, bottom tabs, detail routes)
│   ├── TerminalScreen.kt / TerminalViewModel.kt
│   ├── RemoteScreen.kt / RemoteHost.kt / RemoteViewModel.kt
│   ├── Dashboard*, Logs*, Management*, BotControl*, Servers*, Settings*, ServerEditor*
├── core/
│   ├── ssh/                 # sshj adapter + interfaces (SshClient/SshConnection/ShellChannel/ExecChannel)
│   ├── terminal/            # TerminalSession (PTY) + AnsiStream (renderer)
│   ├── console/             # VeaJsonConsole (control-socket RPC) + SocketProxyConsole (byte bridge)
│   ├── management/          # allowlisted action runner + CommandValidator + status formatting
│   ├── tmux/                # tmux capture-pane command builder + repository
│   ├── system/              # system metrics probe
│   ├── security/            # EncryptedCredentialStore (AES-GCM), SecretRedactor
│   └── designsystem/        # graphite/emerald theme + shared components
└── data/                    # ServerProfile, repositories (SQLite + DataStore)
```

**Layering.** The SSH library is confined to `core/ssh`. `SshClient` / `SshConnection` /
`ExecChannel` / `ShellChannel` are replaceable interfaces; `SshjConnection` is the only
adapter. UI and domain layers never import sshj.

**Design decisions**
1. Android connects to the VPS over SSH; no bot control port is exposed publicly.
2. Credentials and host-key pins are per server profile.
3. The app assumes no fixed bot name, socket path, tmux session, or command set.
4. Console and log transports are configurable independently.
5. Terminal (PTY) and Remote (exec / eval) are separate screens with separate connections.
6. The included socket proxy (`vps/socket-proxy.js`) is a starting point, not
   production-hardened. Review lifecycle, permissions, and SSH forced-command restrictions
   before deployment.

### SSH library
`com.hierynomus:sshj:0.41.2` (Apache-2.0) with BouncyCastle 1.84. Android needs
`packaging.resources.excludes` for duplicate `META-INF/versions/**` — already configured
in `app/build.gradle.kts`.

---

## Tests

```bash
./gradlew :app:testDebugUnitTest        # unit tests
node vps/socket-proxy.test.cjs          # helper protocol: round trip, EOF, drop, SIGTERM
./scripts/ssh-integration-test.sh       # real sshd via podman (pinning, password, proxy, tmux, disconnect)
```

Covers: profile validation, credential redaction, host-key fingerprinting, ANSI stream
rendering, `tmux` command building, the socket-proxy scanner, the management command
validator, console JSON codec, and the legacy-transport migration. The integration
script needs rootless `podman` plus `ssh`, `ssh-keygen`, `ssh-keyscan` (and `sshpass`
for the correct-password check); it creates and removes its own containers.

Both `:app:assembleDebug`/`assembleRelease` and `:app:testDebugUnitTest` are verified
green on this codebase.

---

## Limitations

- **Terminal is line-oriented, not a full-screen terminal emulator.** Good for shell
  commands, logs, and most tools; full-screen TUIs (vim, htop, `tmux attach`) may not
  render pixel-exactly. Upgrade path is marked with `ponytail:` in `AnsiStream` /
  `TerminalSession`.
- **Password auth only** for now (SSH keys are the recommended production path but the
  key-auth flow is not wired into the editor yet).
- **Eval JS** needs the bot to expose the `eval` control handler; without it the Remote
  → Eval call returns an "unknown request" error.
- **The bot must be up to date.** Panels added in a newer app build need the matching
  `lib/control-ext.js` on the server; older bots answer `unknown request: <cmd>`.

---

## Repository layout

```
app/            Android app (Kotlin/Compose)
vps/            socket-proxy helper + protocol test
scripts/        ssh integration test
docs/           PRD, architecture notes, session notes
brief/          product brief (PRD/design)
prompts/        AI coding kickoff prompt
gradle/         wrapper + version catalog
licenses/       third-party font licenses (Inter, JetBrains Mono)
keystore/       local signing material (gitignored)
dist/           built APK copies (gitignored)
```

---

## License

MIT — see [`LICENSE`](LICENSE). Third-party font licenses are in `licenses/`.
