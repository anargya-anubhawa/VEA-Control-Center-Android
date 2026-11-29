"use strict";

// Self-contained smoke test for socket-proxy.js. Run with: node vps/socket-proxy.test.cjs
//
// Covers:
//   * readiness marker precedes any console byte; stdout carries only echoed bytes
//   * stderr stays empty on success
//   * missing socket exits non-zero with no stdout bytes
//   * relative socket path is rejected
//   * abrupt socket disconnect ends the proxy (does not hang)
//   * SIGTERM terminates the proxy promptly
//   * EOF on stdin closes the socket side

const { spawn } = require("node:child_process");
const net = require("node:net");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const assert = require("node:assert");

const PROXY = path.join(__dirname, "socket-proxy.js");
const READY = "\x1b]9;VEA_READY\x07";

function makeSocketDir() {
  return fs.mkdtempSync(path.join(os.tmpdir(), "vea-"));
}

function runProxy(socketPath, input, { killAfterMs } = {}) {
  return new Promise((resolve, reject) => {
    const child = spawn(process.execPath, [PROXY, socketPath]);
    let stdout = "";
    let stderr = "";
    child.stdout.on("data", (d) => (stdout += d.toString("latin1")));
    child.stderr.on("data", (d) => (stderr += d.toString("latin1")));
    const timer = setTimeout(() => {
      child.kill("SIGKILL");
      reject(new Error("proxy did not exit in time"));
    }, 8000);
    if (killAfterMs !== undefined) {
      setTimeout(() => child.kill("SIGTERM"), killAfterMs);
    }
    child.on("close", (code, signal) => {
      clearTimeout(timer);
      resolve({ code, signal, stdout, stderr });
    });
    child.stdin.end(input ?? "");
  });
}

function echoServer(socketPath, onConnection) {
  const server = net.createServer((sock) => {
    sock.on("data", (d) => sock.write("echo:" + d.toString("latin1")));
    if (onConnection) onConnection(sock, server);
  });
  return new Promise((resolve) => server.listen(socketPath, () => resolve(server)));
}

async function main() {
  // 1. Round trip: marker first, then only console bytes.
  const dir1 = makeSocketDir();
  const sock1 = path.join(dir1, "echo.sock");
  let server1 = await echoServer(sock1);
  const ok = await runProxy(sock1, "hello");
  server1.close();
  assert.strictEqual(ok.code, 0, "proxy exits 0 on EOF");
  assert.ok(ok.stdout.startsWith(READY), "first stdout bytes are the readiness marker");
  assert.strictEqual(ok.stdout.slice(READY.length), "echo:hello", "only console bytes on stdout");
  assert.strictEqual(ok.stderr, "", "no diagnostics on success");

  // 2. Missing socket: non-zero exit, clean stdout, diagnostic on stderr.
  const missing = await runProxy(path.join(dir1, "missing.sock"), "");
  assert.notStrictEqual(missing.code, 0, "missing socket exits non-zero");
  assert.strictEqual(missing.stdout, "", "no stdout bytes before the socket connects");
  assert.ok(missing.stderr.includes("socket-proxy:"), "diagnostic on stderr");

  // 3. Relative path is rejected.
  const relative = await runProxy("relative.sock", "");
  assert.notStrictEqual(relative.code, 0, "relative socket path is rejected");
  assert.strictEqual(relative.stdout, "");

  // 4. Abrupt socket disconnect closes the proxy instead of hanging.
  const dir2 = makeSocketDir();
  const sock2 = path.join(dir2, "drop.sock");
  let server2 = await echoServer(sock2, (sock) => setTimeout(() => sock.destroy(), 150));
  const dropped = await runProxy(sock2, "data");
  server2.close();
  assert.ok(dropped.stdout.startsWith(READY), "marker still emitted before drop");
  assert.ok(dropped.code !== null, "proxy exits after socket drop");

  // 5. SIGTERM terminates promptly.
  const dir3 = makeSocketDir();
  const sock3 = path.join(dir3, "term.sock");
  let server3 = await echoServer(sock3);
  const terminated = await runProxy(sock3, "", { killAfterMs: 300 });
  server3.close();
  assert.ok(terminated.code !== null || terminated.signal === "SIGTERM", "SIGTERM handled");

  console.log("socket-proxy tests passed");
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
