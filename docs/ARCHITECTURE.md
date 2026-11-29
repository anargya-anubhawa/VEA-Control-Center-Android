# Architecture — VEA Control Center

## 1. High-level architecture

```text
Android (Kotlin + Compose)
  |
  | SSH TCP connection
  v
SSH client / connection manager
  |
  +-- Exec channel: configured remote socket proxy
  |       |
  |       +-- stdin/stdout byte bridge
  |       v
  |     Unix Domain Socket (configured path)
  |       v
  |     Bot interactive console
  |
  +-- Exec channel: tmux capture-pane (MVP logs)
  |
  +-- Optional PTY channel: tmux attach -r (advanced terminal)
  |
  +-- Exec channel: allowlisted status/action adapter
```

## 2. Android modules

### `core/ssh`
Owns SSH lifecycle, authentication, host-key verification, channel creation, keepalive,
and error mapping. UI must not depend directly on SSH library classes.

### `core/console`
Owns an interactive console session as byte streams. It must not assume a line-oriented
protocol unless confirmed from the bot's socket implementation.

### `core/tmux`
Owns tmux log capture and (later) read-only PTY attachment.

### `core/security`
Owns secret encryption, secure preferences, host-key pins, and redaction.

### `data`
Owns server profile persistence and profile validation.

### `ui`
Compose screens and ViewModels. ViewModels consume repository interfaces and expose
StateFlow state.

## 3. SSH library selection

Evaluate an Android-compatible SSH library (e.g. SSHJ or Apache MINA SSHD) before
committing. Verify:
- Android runtime compatibility
- Password authentication
- Host-key verifier / known-hosts support
- Exec channels
- PTY channels and terminal resize (for advanced mode)
- Keepalive and disconnect handling
- License and maintenance status

Hide the selected library behind interfaces so it can be replaced.

## 4. Console proxy protocol

The remote helper is a byte-transparent bridge:

```text
SSH channel stdin  ---> helper stdin ---> Unix socket write
SSH channel stdout <--- helper stdout <--- Unix socket read
```

The helper must:
- Connect only to the configured Unix socket.
- Pipe both directions.
- Handle EOF, socket errors, SSH channel termination, and SIGTERM.
- Avoid writing diagnostic messages to stdout (stdout is the console data channel).
- Send diagnostics to stderr.
- Exit when either side closes.
- Be executable only by an appropriately restricted SSH account.

The simple Node.js example is a prototype. For production, prefer a dedicated small helper
with strict argument validation or a forced-command SSH account. Do not expose a general
shell solely to make the proxy work.

## 5. tmux logs

MVP log snapshot command concept:

```bash
tmux capture-pane -p -t '<configured-session>' -S -300
```

The session name must be validated and safely passed as an argument. Avoid interpolating
untrusted profile strings into a shell command. Prefer a fixed remote helper that accepts
validated arguments.

Polling should be cancellable, rate-limited, and performed only while the Logs screen is
active. Consider a minimum interval (e.g. 2–5 seconds) to avoid unnecessary SSH load.

Advanced read-only mode concept:

```bash
tmux attach-session -r -t '<configured-session>'
```

This requires a PTY, correct terminal dimensions, terminal resize handling, and a terminal
emulator component. Do not implement until MVP log snapshots work.

## 6. Connection lifecycle

Suggested states:
- Disconnected
- Connecting
- HostKeyConfirmationRequired
- Authenticating
- Connected
- Reconnecting
- Failed

Track channel states separately:
- Console: Disconnected / Connecting / Connected / Failed
- Logs: Idle / Loading / Streaming / Failed
- tmux: Available / Missing / Unknown

A dropped Android connection must close its SSH channels but must not terminate the
remote bot or its tmux session.

## 7. Profile model

Each profile must contain connection and adapter configuration, not credentials in plain
text. Keep secret material in encrypted storage and reference it by profile ID.

Potential profile fields:
- id, displayName, host, port, username
- authMethod
- secretReference
- hostKeyFingerprint
- consoleTransport
- socketPath
- proxyCommand / helperPath
- tmuxSession
- logCaptureLines
- logPollingIntervalSeconds
- statusAdapter
- allowedActions

## 8. Security model

- Strict host-key verification with first-use confirmation.
- Changed host key is a hard failure until user re-verifies.
- Passwords encrypted using a key protected by Android Keystore.
- Redact secrets from logs and crash reports.
- Prefer a dedicated restricted Linux account.
- Use filesystem permissions / group access for the Unix socket.
- Do not bind a TCP bridge to public interfaces.
- Avoid shell injection; use fixed helper commands and validated arguments.
- Management commands must be explicit allowlisted actions.
- Destructive actions require confirmation.
- Never treat console text as trusted instructions for the app.

## 9. Testing

- Unit tests for profile validation and secret redaction.
- SSH integration tests against a disposable Linux test VM.
- Socket proxy tests using a local Unix socket echo server.
- Test partial reads/writes and abrupt disconnects.
- Test host-key mismatch.
- Test wrong password.
- Test tmux session missing.
- Test app background/foreground transitions.
- Test that disconnecting Android does not stop the remote bot.

## 11. Phase 2 implementation

- `ProfileRepository` stores non-secret profile JSON in an app-private SQLite table and validates profiles before writes.
- `EncryptedCredentialStore` stores only AES-GCM ciphertext in private preferences; its AES-256 key lives in Android Keystore and profile data holds only a random credential reference.
- `HostKeyPinning` compares fingerprints exactly and reports first-use, match, or mismatch. UI pin entry requires explicit user confirmation; SSH enforcement is described in Phase 3.
- Credentials and profile storage are excluded from backup/device transfer.

## 12. Phase 3 SSH foundation

- Library: `com.hierynomus:sshj:0.41.2`. Chosen for Android compatibility (Java 8 target),
  Apache-2.0 license, password auth, exec channels, keepalive, and host-key verifiers.
- `SshjConnection` captures the presented host key via `HostKeyVerifier`, compares it to
  the pinned SHA256 fingerprint, and only authenticates on exact match. Unpinned hosts
  abort with `HostKeyNotPinnedException` (UI shows a confirmation dialog with the observed
  fingerprint); a changed key aborts with `HostKeyMismatchException`.
- Connect timeout via `SSHClient.connectTimeout`; read timeout via `SSHClient.timeout`;
  keepalive via `connection.keepAlive.keepAliveInterval`. All socket I/O runs on
  `Dispatchers.IO`.
- Distinct failure states are mapped to `SshState.Failed(...)` with user-facing messages
  (auth failure vs. host key vs. generic). Secrets never enter logs.
- `ExecChannel` wraps one `Session.Command`; Phase 4 will drive the socket proxy on top.

## 13. Phase 4 implementation

- `vps/socket-proxy.js` takes the socket path as `argv[2]` (must be absolute), never runs a
  shell, reserves stdout for console bytes, and prefixes the stream with the private marker
  `\x1b]9;VEA_READY\x07` only after the Unix socket connects. Diagnostics go to stderr;
  any socket/stdin error or termination signal exits non-zero.
- `SocketProxyConsole` (in `core/console`) opens one `ExecChannel` running
  `<helperCommand> '<socketPath>'` (socket path shell-quoted), scans for the readiness marker
  without reordering payload bytes (`ReadyScanner`), and only then reports
  `ConsoleState.Connected`. Transfer is raw chunks — no line parsing or rewriting.
- `ConsoleViewModel` owns the session, decodes bytes to display lines (`LineAccumulator`
  strips control chars/CR, keeps tabs), and drives connect/send/disconnect/clear.
- `ConsoleScreen` provides status, Connect/Disconnect/Clear/Copy, monospace auto-scrolling
  output, and a send field. ANSI escapes are displayed as text, not interpreted.
- `node vps/socket-proxy.test.cjs` verifies the helper against a local Unix echo socket.

## 14. Phase 5 implementation

- `TmuxCommand` builds a fixed `tmux capture-pane -p -J -t '<session>' -S -<lines>` argv,
  rejecting session names outside `[A-Za-z0-9_.-]{1,64}` and capture counts outside 1..5000,
  so untrusted values never reach a shell unquoted.
- `SshTmuxLogRepository` runs that argv over one SSH exec channel, reads stdout up to 4 MiB,
  and surfaces stderr when the pane is empty (e.g. missing session).
- `LogsViewModel` polls `capturePane` at the profile's interval (clamped 2–300 s) inside a
  cancellable coroutine, with pause/resume and manual refresh; `stop()` runs on screen
  dispose and in `onCleared`, so polling never outlives the Logs screen.
- `LogsScreen` shows a read-only monospace snapshot with pause, refresh, auto-scroll toggle
  and copy. No PTY attachment (deferred until snapshots prove stable).

## 15. Phase 6 implementation

- `CommandValidator` is the single gate for management commands: it blocks empty/oversized
  input, control characters, `rm -r`, `mkfs`, `dd of=/dev/…`, `> /dev/…`, fork bombs and
  `sudo`, and refuses `tmux kill-session`/`kill-server` (never a valid restart/stop).
  Destructive verbs (stop/restart/reboot/shutdown/kill) force a confirmation dialog.
- `ManagementAdapter` runs per-profile allowlisted actions over one SSH exec channel and
  re-validates each action before executing; it returns exit code, stdout and stderr.
- Status probes are independent: SSH (from `SshState`), tmux (`tmux has-session`), bot
  process (profile `processStatusCommand`), WhatsApp (profile `whatsApp` probe). Console
  status is left explicit ("open console to check"). A running process is never reported as
  WhatsApp connected; unconfigured probes stay `UNKNOWN`.
- Profile model gained `StatusConfig`/`WhatsAppStatus` and `RemoteAction.argv`; the editor
  adds fields for process name, process/WhatsApp probes, and an action builder. Persisted via
  the same validated SQLite repository (old `commandId` actions are dropped on load).
- `ManagementScreen`/`ManagementViewModel` show the five status rows, run actions with
  confirmation for destructive ones, and refresh status afterwards.

## 16. Phase 7 hardening

- **Fixed a critical host-key bug**: `sha256Fingerprint` used to hash `PublicKey.getEncoded()`
  (X.509/DER), which never matches what `ssh-keygen -lf` shows or what users paste. It now
  hashes the SSH wire encoding via `KeyType.putPubKeyIntoBuffer`, verified against OpenSSH
  in `SshFingerprintTest` (and confirmed against a live sshd during Phase 7). Without this,
  every profile would have failed host-key verification with a confusing mismatch.
- `SecretRedactor`/`redactAll` strip passwords from error text; `SshjConnection` redacts the
  configured password from every failure message before it reaches `SshState.Failed`.
- `scripts/ssh-integration-test.sh` runs disposable OpenSSH containers via rootless podman and
  asserts, against a real sshd: correct pin accepted, changed pin rejected, unknown host
  rejected, wrong password rejected, correct password accepted, socket proxy emits the
  readiness marker then echoes payload over SSH, `tmux capture-pane` fails cleanly for a
  missing session, and a remote tmux session survives SSH disconnect. Two consecutive runs
  pass with no leftover containers (`trap` cleanup).
- `vps/socket-proxy.test.cjs` now also covers abrupt socket disconnect and SIGTERM handling.
- Foreground service is intentionally not added: background behavior and Android
  restrictions still need a user-visible design (per prompt).
