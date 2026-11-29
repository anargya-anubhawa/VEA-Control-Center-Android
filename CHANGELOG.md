# Changelog

All notable changes to **VEA Control Center** (Android) are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [2.0.0] — 2026-11-29

First public **VEA** release of the app, tracking the VEA bot **2.0** line.

### Added

- **Five-tab shell**: Dashboard, Servers, Terminal, Remote, Settings.
- **Dashboard** — live CPU / RAM / disk / uptime metrics over SSH; quick bot
  restart/stop.
- **Servers** — add / edit / delete profiles, test SSH, pin host key, jump to
  Logs, Management and Bot control. Each profile stores its own host,
  credentials, console transport, tmux session, log source and allowlisted
  actions, so the app is not hard-wired to one bot layout.
- **Terminal** — interactive PTY shell (`Session.allocatePTY` + `startShell` via
  sshj), auto-connect with a saved password, byte-accurate input, ANSI/VT
  stripping with `\r` redraw handling and UTF-8 across chunk boundaries.
- **Remote ops** — run a shell command on the VPS or `eval` JS inside the running
  bot through the bot's control socket (`eval` RPC, `await` supported,
  JSON-serialised result).
- **Logs** — four sources over SSH: tmux pane, log file, systemd journal, or a
  custom command; text/level filters, pause/resume, auto-scroll, copy.
- **Control bridge** — newline-delimited JSON-RPC to the bot's local socket
  (`/tmp/vea-console.sock`, override with `CONSOLE_PIPE`) via a `node` exec
  bridge; nothing is exposed on the public internet.
- **Security** — SSH-only transport; optional biometric unlock; release signing
  configured from environment variables only (`VEA_KEYSTORE_PASS`, `VEA_KEY_ALIAS`,
  `VEA_KEY_PASS`), never committed.

### Notes

- Requires the bot's `lib/control-server.js` + `lib/control-ext.js`. If the bot
  is older than the app, panels report `unknown request: <cmd>` instead of
  crashing — redeploy `control-ext.js` and restart the bot.
- Built with Kotlin + Jetpack Compose, Material 3, minSdk 26, target/compile
  SDK 35.

---

## [1.0.0] — 2025

- Initial app as **GX-ID Remote**, later rebranded to VEA Control Center.
