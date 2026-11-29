#!/usr/bin/env bash
# Real SSH integration harness for VEA Control Center (Phase 7).
# Requires rootless podman. Runs everything ephemerally and tears down on exit.
#
#   ./scripts/ssh-integration-test.sh
#
# Env overrides: IMAGE, HOST_PORT
#
# This starts two disposable OpenSSH containers to exercise the behaviours Phase 7 needs
# against a live sshd, then cleans up:
#   1. host-key pinning: correct key accepted, changed key rejected, unknown key rejected
#   2. wrong password is rejected, right password accepted
#   3. socket proxy bridges stdin/stdout through a real Unix socket over SSH
#   4. tmux capture fails cleanly when the session is missing
#   5. disconnecting the SSH channel leaves the remote tmux session running
#
# Expectations mirror the app's core logic (core/ssh, vps/socket-proxy.js) so the same
# assertions hold for the Kotlin adapter once it runs on-device.

set -euo pipefail

IMAGE="${IMAGE:-docker.io/linuxserver/openssh-server:latest}"
HOST_PORT="${HOST_PORT:-2222}"
CONTAINER="vea-itest-$$"
WORK="$(mktemp -d)"
KEY="$WORK/id_ed25519"
HOSTKEY1="$WORK/hostkey1"
HOSTKEY2="$WORK/hostkey2"
KNOWN="$WORK/known_hosts"
FAILURES=0

log()  { printf '\n=== %s\n' "$*"; }
pass() { printf 'PASS: %s\n' "$*"; }
fail() { printf 'FAIL: %s\n' "$*"; FAILURES=$((FAILURES+1)); }
cleanup() { podman rm -f "$CONTAINER" >/dev/null 2>&1 || true; rm -rf "$WORK"; }
trap cleanup EXIT

require() { command -v "$1" >/dev/null 2>&1 || { echo "missing dependency: $1" >&2; exit 2; }; }
require podman
require ssh
require ssh-keygen
require ssh-keyscan

ssh_common=(
  -o ConnectTimeout=8
  -o BatchMode=yes
  -o LogLevel=ERROR
  -o IdentitiesOnly=yes
  -i "$KEY"
  -p "$HOST_PORT"
  -o StrictHostKeyChecking=yes
  -o UserKnownHostsFile="$KNOWN"
)

# Port on the host that the app's own SSH client would talk to. The app is not driven
# here; this script verifies sshd behaviour and the helper protocol end to end.
echo "image: $IMAGE  host port: $HOST_PORT  work: $WORK"

log "Start disposable server"
podman run -d --name "$CONTAINER" \
  -p "127.0.0.1:${HOST_PORT}:2222" \
  -e PASSWORD_ACCESS=false \
  -e USER_NAME=operator \
  "$IMAGE" >/dev/null

# Wait for sshd to accept TCP connections.
for _ in $(seq 1 40); do
  if (exec 3<>"/dev/tcp/127.0.0.1/${HOST_PORT}") 2>/dev/null; then exec 3>&-; break; fi
  sleep 0.5
done
# TCP open does not mean sshd finished host-key setup; wait for the keyscan to return keys.
for _ in $(seq 1 40); do
  if ssh-keyscan -t ed25519 -p "$HOST_PORT" 127.0.0.1 2>/dev/null | grep -q 'ssh-ed25519'; then break; fi
  sleep 0.5
done

ssh-keygen -q -t ed25519 -N '' -f "$KEY"
podman exec -u 0 "$CONTAINER" sh -c '
  mkdir -p /config/.ssh && chown 911:911 /config/.ssh && chmod 700 /config/.ssh
' >/dev/null
podman cp "$KEY.pub" "$CONTAINER:/config/.ssh/authorized_keys"
podman exec -u 0 "$CONTAINER" sh -c '
  chown 911:911 /config/.ssh/authorized_keys && chmod 600 /config/.ssh/authorized_keys
' >/dev/null

# Ship the real helper into the container so test 3 exercises production code.
podman cp "$(dirname "$0")/../vps/socket-proxy.js" "$CONTAINER:/tmp/socket-proxy.js"

# The tests drive the helper with node; install it in the disposable image when missing.
if ! podman exec "$CONTAINER" sh -c 'command -v node' >/dev/null 2>&1; then
  podman exec -u 0 "$CONTAINER" sh -c 'apk add --no-cache nodejs >/dev/null 2>&1' >/dev/null 2>&1 || true
fi
HAVE_NODE=no
if podman exec "$CONTAINER" sh -c 'command -v node' >/dev/null 2>&1; then HAVE_NODE=yes; fi


# ---------------------------------------------------------------------------
log "1. Host-key pinning"
# Snapshot the server's real ed25519 key in known_hosts (hashed) format.
# plain "host keytype b64" and "host:port keytype b64" forms are NOT accepted by ssh when
# a non-default port is used; bracketed "[host]:port" is. ssh-keyscan prints that form and
# is what users copy from. keyscan writes a leading banner; filter to key lines.
ssh-keyscan -t ed25519 -p "$HOST_PORT" 127.0.0.1 2>/dev/null | grep -v '^#' > "$WORK/scan" || true
awk 'NF>=3 {print $3}' "$WORK/scan" > "$WORK/key.b64"
if [ ! -s "$WORK/key.b64" ]; then fail "could not read the server host key"; fi
printf '[127.0.0.1]:%s ssh-ed25519 %s\n' "$HOST_PORT" "$(cat "$WORK/key.b64")" > "$KNOWN"

# First -o wins, so the per-call known_hosts must precede the default in ssh_common.
ssh_run() { local kh="$1"; shift; ssh -o UserKnownHostsFile="$kh" "${ssh_common[@]}" "$@"; }

if ssh_run "$KNOWN" operator@127.0.0.1 'echo PIN_OK' | grep -q PIN_OK; then
  pass "correct pinned host key is accepted"
else
  fail "correct pinned host key was rejected"
fi

ssh-keygen -q -t ed25519 -N '' -f "$HOSTKEY2"
printf '[127.0.0.1]:%s ssh-ed25519 %s\n' "$HOST_PORT" "$(cut -d' ' -f2 "$HOSTKEY2.pub")" > "$WORK/wrong_known"
wrong_out=$(ssh_run "$WORK/wrong_known" operator@127.0.0.1 'echo SHOULD_NOT' 2>&1) || true
if echo "$wrong_out" | grep -qiE "HOST IDENTIFICATION HAS CHANGED|host key verification failed|REMOTE HOST IDENTIFICATION"; then
  pass "changed host key is rejected"
else
  fail "changed host key was not rejected: $(echo "$wrong_out" | head -1)"
fi

: > "$WORK/empty_known"
unknown_out=$(ssh_run "$WORK/empty_known" operator@127.0.0.1 'echo SHOULD_NOT' 2>&1) || true
if echo "$unknown_out" | grep -qiE "no .*host key is known|host key verification failed"; then
  pass "unknown host key is rejected without a pin"
else
  fail "unknown host key was not rejected: $(echo "$unknown_out" | head -1)"
fi

# ---------------------------------------------------------------------------
log "2. Password authentication (wrong vs right)"
# A second disposable instance runs with password auth enabled. The linuxserver image
# only accepts the literal password "password" for USER_PASSWORD; both cases are checked.
PWC=vea-itest-pw-$$
PWP=2299
podman run -d --name "$PWC" -p "127.0.0.1:${PWP}:2222" \
  -e PASSWORD_ACCESS=true -e USER_NAME=operator -e USER_PASSWORD=password \
  "$IMAGE" >/dev/null
trap 'podman rm -f "$PWC" >/dev/null 2>&1 || true; cleanup' EXIT
for _ in $(seq 1 60); do
  if ssh-keyscan -t ed25519 -p "$PWP" 127.0.0.1 2>/dev/null | grep -q ssh-ed25519; then break; fi
  sleep 0.5
done
pw_scan=$(ssh-keyscan -t ed25519 -p "$PWP" 127.0.0.1 2>/dev/null | grep -v '^#' | awk 'NF>=3 {print $3}' | head -1)
printf '[127.0.0.1]:%s ssh-ed25519 %s\n' "$PWP" "$pw_scan" > "$WORK/pw_known"
pw_opts=(
  -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$WORK/pw_known"
  -o LogLevel=ERROR -o ConnectTimeout=8 -p "$PWP"
  -o PreferredAuthentications=password -o PubkeyAuthentication=no
  -o NumberOfPasswordPrompts=1
)

wrong_out=$(sshpass -p wrong-password ssh "${pw_opts[@]}" -o BatchMode=no operator@127.0.0.1 'echo SHOULD_NOT' 2>&1 </dev/null) || true
if echo "$wrong_out" | grep -qiE "permission denied|authentication failed"; then
  pass "wrong password is rejected"
else
  fail "wrong password was not rejected: $(echo "$wrong_out" | head -1)"
fi

right_out=$(sshpass -p password ssh "${pw_opts[@]}" -o BatchMode=no operator@127.0.0.1 'echo PW_OK' 2>&1 </dev/null) || true
if echo "$right_out" | grep -q PW_OK; then
  pass "correct password authenticates"
else
  fail "correct password was not accepted: $(echo "$right_out" | head -1)"
fi
podman rm -f "$PWC" >/dev/null 2>&1 || true

# ---------------------------------------------------------------------------
log "3. Socket proxy over SSH"
if [ "$HAVE_NODE" != "yes" ]; then
  echo "SKIP: node not available in the test image"
  SOCK=""
fi
SOCK="${SOCK:-/tmp/console.sock}"
if [ "$HAVE_NODE" = "yes" ]; then
# Start an echo Unix socket inside the container, then bridge it through the proxy.
podman exec -d -u 911 "$CONTAINER" node -e '
const net = require("node:net");
const p = process.argv[1];
try { require("node:fs").unlinkSync(p); } catch {}
net.createServer((s) => s.on("data", (d) => s.write("echo:" + d.toString("latin1"))))
  .listen(p);
' "$SOCK" >/dev/null 2>&1 || true
# Wait for the socket to exist inside the container.
for _ in $(seq 1 20); do
  if podman exec "$CONTAINER" test -S "$SOCK"; then break; fi
  sleep 0.3
done

sleep 1
BRIDGED=$(printf 'ping' | ssh_run "$KNOWN" operator@127.0.0.1 "node /tmp/socket-proxy.js '$SOCK' 2>/tmp/proxy.err" 2>/dev/null | tr -d '\r') || true
if [ -z "$BRIDGED" ]; then
  echo "proxy stderr: $(podman exec "$CONTAINER" sh -c 'cat /tmp/proxy.err 2>/dev/null' | head -3)"
fi
if [[ "$BRIDGED" == *VEA_READY* && "$BRIDGED" == *"echo:ping"* ]]; then
  pass "socket proxy emits readiness marker then echoes payload"
else
  fail "socket proxy round trip failed: $(printf '%s' "$BRIDGED" | xxd -p | head -1)"
fi
fi

# ---------------------------------------------------------------------------
log "4. tmux session missing"
if ssh_run "$KNOWN" operator@127.0.0.1 \
    "tmux capture-pane -p -t 'missing-session' -S -10" >/dev/null 2>&1; then
  fail "tmux capture succeeded for a missing session (expected failure)"
else
  pass "tmux capture fails cleanly when the session is missing"
fi

# ---------------------------------------------------------------------------
log "5. Disconnect does not stop the remote session"
# Simulate a long-lived tmux session and verify it survives an SSH disconnect.
podman exec -u 0 "$CONTAINER" sh -c 'apk add --no-cache tmux >/dev/null 2>&1 || true' >/dev/null 2>&1 || true
if ssh_run "$KNOWN" operator@127.0.0.1 'command -v tmux' >/dev/null 2>&1; then
  ssh_run "$KNOWN" operator@127.0.0.1 'tmux new-session -d -s bot "sleep 120"' >/dev/null
  # New connection after the previous one closed; session must still exist.
  if ssh_run "$KNOWN" operator@127.0.0.1 'tmux has-session -t bot' >/dev/null 2>&1; then
    pass "remote tmux session survives SSH disconnect"
  else
    fail "remote tmux session disappeared after disconnect"
  fi
else
  echo "SKIP: tmux not available in the test image"
fi

# ---------------------------------------------------------------------------
log "Summary"
if [ "$FAILURES" -eq 0 ]; then
  echo "All SSH integration checks passed"
else
  echo "$FAILURES check(s) failed"
  exit 1
fi
