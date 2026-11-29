# Product Requirements Document — VEA Control Center

**Product type:** Native Android application  
**Working name:** VEA Control Center  
**Primary user:** Owner/operator of one or more WhatsApp bots hosted on Linux VPSs  
**Product principle:** One generic remote-control app that can connect to different bot installations through configurable server profiles.

## 1. Product vision

VEA Control Center lets an operator securely connect from Android to a Linux VPS over SSH,
interact with a bot's existing console, inspect its tmux logs, and perform explicitly
configured management actions. The app must not be coupled to VEA's internal
implementation. VEA is the first supported profile, not the only supported bot.

## 2. Goals

- Connect to multiple VPSs using per-profile SSH settings.
- Support SSH password authentication in the MVP and leave room for private-key auth.
- Verify and pin SSH host fingerprints.
- Connect to an interactive Unix Domain Socket through a remote helper process.
- Display interactive console input/output without changing the bot's console protocol.
- Read logs from a configured tmux session.
- Offer safe, configurable bot actions such as status, start, stop, and restart.
- Clearly distinguish SSH connectivity, console connectivity, tmux availability, process status, and WhatsApp session status.
- Keep the bot running if the Android app disconnects or is closed.

## 3. Non-goals

- Reimplementing the WhatsApp bot.
- Replacing Baileys or other WhatsApp libraries.
- Requiring a public HTTP control API.
- Automatically managing arbitrary Linux processes.
- Storing or displaying WhatsApp session credentials.
- Assuming all bots use the same socket path, tmux session, or command vocabulary.

## 4. Target users and primary workflows

### Workflow A — Add a server

1. User creates a server profile.
2. Enters a friendly name, host/IP, SSH port, username, and authentication method.
3. Enters a password (or later selects a private key).
4. Configures the console transport:
   - SSH command that launches a socket proxy, or
   - another explicitly supported adapter.
5. Configures the Unix socket path and tmux session name.
6. Tests SSH connectivity.
7. Reviews and accepts the host fingerprint on first connection.
8. Saves the profile securely.

### Workflow B — Use the interactive console

1. User selects a server profile.
2. App establishes SSH.
3. App opens an SSH exec channel running the configured socket proxy.
4. App forwards input bytes to the proxy's stdin and renders stdout as console output.
5. App handles disconnects without stopping the remote bot.
6. User can reconnect and start a new console session.

### Workflow C — View logs

1. User selects Logs.
2. App runs a safe, configured tmux read operation.
3. MVP may poll `tmux capture-pane` at a configurable interval.
4. Advanced mode may attach to tmux through an SSH PTY in read-only mode.
5. User can pause, resume, clear the local view, and change the capture limit.

### Workflow D — Manage the bot

1. App displays only actions configured for the selected profile.
2. Actions run through a constrained remote adapter.
3. Destructive actions require confirmation.
4. App reports command result and refreshes status.
5. Restart/stop must target the bot process, not blindly kill the entire tmux session.

## 5. Functional requirements

### FR-01: Server profiles

Each profile must support:
- Display name
- Hostname or IP
- SSH port (default 22)
- SSH username
- Authentication mode
- Password reference in secure storage (optional remember-me)
- Host-key fingerprint
- Console transport type
- Remote socket path
- Remote helper path or command
- tmux session name
- Log capture limit and polling interval
- Optional status and management command definitions

Profiles must be independent. No hard-coded host, password, username, socket path, tmux session, or bot name.

### FR-02: SSH connection

- Establish SSH over TCP.
- Support password authentication for MVP.
- Verify host key before authentication is trusted.
- Pin accepted host fingerprints per profile.
- Warn and block on unexpected host-key changes.
- Support connection timeout, keepalive, and explicit disconnect.
- Surface meaningful connection states and errors.

### FR-03: Interactive console

- Use SSH exec channel to launch a remote socket proxy.
- Bridge SSH stdin/stdout to the Unix socket without parsing or rewriting console payloads.
- Preserve interactive session semantics.
- Handle partial reads, backpressure, EOF, channel close, and socket errors.
- Do not use shell string concatenation with untrusted user input.
- Do not claim the console is connected until the remote socket connection succeeds.

### FR-04: Logs

- MVP: `tmux capture-pane` via a safely constructed remote command.
- Support configurable session name and capture limit.
- Polling must be cancellable and must stop when leaving the screen/disconnecting.
- Later: SSH PTY + read-only tmux attach.
- ANSI color support is desirable; raw log text must remain readable without it.

### FR-05: Status and actions

- Status sources must be profile-configurable.
- Distinguish SSH, console, tmux, process, and WhatsApp statuses.
- Management actions must be allowlisted per profile.
- Require confirmation for stop/restart.
- Never assume a tmux session being present means WhatsApp is connected.

### FR-06: Security

- Store secrets encrypted using Android Keystore-backed encryption.
- Do not log passwords, private keys, or authentication payloads.
- Verify host keys and detect changed keys.
- Do not expose remote Unix sockets publicly.
- Prefer a dedicated restricted SSH account.
- Restrict the remote helper to the required socket and operations.
- Avoid a general-purpose arbitrary shell terminal in the MVP.
- Sanitize profile values before using them in remote commands.

### FR-07: UX

- Material 3, dark-first, responsive phone UI.
- Dashboard, Console, Logs, Server Profiles, Settings.
- Show the active server/profile clearly.
- Show independent connection indicators.
- Provide reconnect and disconnect controls.
- Console supports copy, select, clear-view, and keyboard input.
- Logs support pause/resume and auto-scroll.

## 6. Suggested navigation

- Servers
- Overview
- Console
- Logs
- Management
- Settings

The app should support an empty state before a profile is configured.

## 7. MVP acceptance criteria

1. User can create and save at least two independent server profiles.
2. Each profile can use a different host, SSH port, username, password, socket path, and tmux session.
3. First-time host-key acceptance is explicit.
4. A changed host key blocks connection until the user resolves it.
5. App can connect over SSH using password authentication.
6. App can open the configured socket proxy and exchange interactive bytes.
7. Console disconnect does not stop the remote bot.
8. App can display a configured tmux pane snapshot.
9. Logs polling stops when the screen is inactive or connection is closed.
10. No secret is stored in plaintext or written to logs.
11. No management action can run unless explicitly configured for that profile.

## 8. Future enhancements

- SSH private-key authentication and key import.
- Read-only interactive tmux terminal using PTY.
- Background connection via Android foreground service, only when user opts in.
- Push notifications via a separate authenticated notification design.
- Multiple bot adapters and profile templates.
- Metrics such as CPU, RAM, disk, and uptime.
- Export/import profile configuration without secrets.
- Biometric unlock for stored credentials.

## 9. Initial VEA profile

Suggested initial profile values (editable by user):
- Name: VEA VPS
- Console transport: SSH exec + socket proxy
- Unix socket path: `/tmp/vea-console.sock`
- tmux session: user-provided value (must be discovered on VPS)
- SSH port: 22 by default
- Authentication: password
- Remote helper: installed at a configurable path, e.g. `/opt/vea-control/socket-proxy.js`

These are defaults for the first installation only. They must not be global assumptions in app code.
