# AI Coding Prompt — Start Building VEA Control Center

You are the senior Android engineer responsible for implementing **VEA Control Center**.
Read `README.md`, `docs/PRD.md`, and `docs/ARCHITECTURE.md` before changing code.

## Product context

Build a native Android app in Kotlin with Jetpack Compose. The app remotely manages
WhatsApp bots hosted on Linux VPSs over SSH. It must be generic and support multiple
independent server profiles. VEA is only the first target profile.

The first known VEA installation has:
- Interactive Unix Domain Socket at `/tmp/vea-console.sock`
- Bot logs in a single tmux session (the actual session name must be configured/discovered)
- Bot process managed by tmux
- SSH password authentication
- Node.js bot runtime

Do not hard-code these values globally. Put them in an editable server profile.

## Critical constraints

1. Do not modify or require changes to the bot's existing console protocol.
2. Do not expose the Unix socket to the public internet.
3. Do not introduce a public HTTP control API.
4. Do not assume the tmux session name.
5. Do not assume all bots have the same commands or status output.
6. Do not implement arbitrary shell execution as the default control mechanism.
7. Do not store passwords in plaintext.
8. Verify SSH host keys; never silently accept a changed host key.
9. Disconnecting the Android app must not stop the remote bot or tmux session.
10. Keep SSH implementation behind interfaces to allow replacing the library.

## First task: inspect and plan

- Inspect the existing starter structure.
- Identify missing Gradle configuration and required Android files.
- Propose a short implementation plan with file-by-file changes.
- Choose an Android-compatible SSH library only after checking its current Android compatibility, license, and required feature support. Do not guess dependency versions.
- Keep the build reproducible and document selected versions.

## Implementation order

### Phase 1 — App foundation
- Configure Gradle, Kotlin, Compose, Material 3, navigation, and app theme.
- Build a dark-first shell with Servers, Overview, Console, Logs, Management, and Settings.
- Add empty states and a server-profile creation flow.
- Ensure the app builds before implementing SSH.

### Phase 2 — Profiles and security
- Implement generic server profiles.
- Store non-secret configuration in a local database or DataStore.
- Store passwords only in encrypted storage backed by Android Keystore.
- Add host fingerprint confirmation and strict host-key pinning.
- Add profile editing, deletion, and connection testing.

### Phase 3 — SSH foundation
- Implement `SshClient`, `SshConnection`, and channel abstractions.
- Add password authentication.
- Add connection timeout, keepalive, cancellation, and graceful disconnect.
- Surface distinct connection and authentication errors.
- Add integration tests against a disposable Linux SSH server.

### Phase 4 — Interactive socket console
- Implement the remote socket proxy under `vps/`.
- Ensure stdout is reserved exclusively for console bytes; diagnostics go to stderr.
- Bridge SSH stdin/stdout to the remote socket without line parsing or payload rewriting.
- Handle backpressure, EOF, channel close, and socket errors.
- Implement Compose console UI with input, output, auto-scroll, copy, and clear-view.
- Do not claim connected until the helper confirms the socket connection.

### Phase 5 — tmux logs
- Implement an MVP log snapshot using a fixed remote helper or safely validated arguments.
- Make session name configurable per profile.
- Add cancellable polling while Logs screen is active.
- Add pause/resume and auto-scroll.
- Do not add PTY terminal attachment until snapshot logs are stable.

### Phase 6 — Management adapter
- Implement per-profile allowlisted actions.
- Add status checks for SSH, console, tmux, bot process, and WhatsApp independently.
- Do not infer WhatsApp connectivity from process existence.
- Require confirmation for destructive actions.
- Never use `tmux kill-session` as a generic restart operation.

### Phase 7 — hardening
- Add host-key mismatch tests, wrong-password tests, socket disconnect tests, tmux-missing tests.
- Verify secrets never appear in logs.
- Verify app disconnect leaves bot and tmux running.
- Add optional foreground service only after user-visible background behavior and Android restrictions are designed.

## Code quality requirements

- Use MVVM or a similarly clear separation.
- Use Kotlin Coroutines and StateFlow.
- Keep Compose UI free of SSH-library implementation details.
- Add unit tests for profile validation and state transitions.
- Use dependency injection only where it improves testability.
- Avoid overengineering and unnecessary abstractions.
- Keep the app usable on common Android phone sizes.
- Provide clear errors and loading states.
- Do not add fake data to production screens; use explicit preview/sample data only.

## Deliverables

At the end of each phase:
1. List files created/modified.
2. Explain architectural decisions.
3. Provide exact build and test commands.
4. Report known limitations.
5. Do not claim a build or test passed unless it was actually run.

Start by inspecting the repository and completing Phase 1. Do not attempt all phases in one giant change.
