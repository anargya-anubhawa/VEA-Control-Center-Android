#!/usr/bin/env node
"use strict";

// Byte-transparent bridge between the SSH exec channel and a Unix Domain Socket.
//
//   SSH channel stdin  ---> this stdin  ---> Unix socket write
//   SSH channel stdout <--- this stdout <--- Unix socket read
//
// Contract:
//   * stdout carries ONLY console bytes, prefixed by a single readiness line:
//       \x1b]9;VEA_READY\x07
//     The client waits for that sequence before showing "connected"; it is emitted only
//     after the socket connection is established.
//   * stderr carries human diagnostics only.
//   * no line parsing, no payload rewriting, no shell usage.
//   * exits when stdin ends, the socket closes, or a signal arrives.
//
// Usage (fixed command, not a general shell):
//   node socket-proxy.js <absolute-socket-path>
// The path is validated and must be absolute; prefer a forced-command SSH account.

const net = require("node:net");
const { isAbsolute } = require("node:path");

const READY = Buffer.from("\x1b]9;VEA_READY\x07", "latin1");
const socketPath = process.argv[2];

function fail(message) {
  process.stderr.write(`socket-proxy: ${message}\n`);
  process.exitCode = 1;
}

if (!socketPath || !isAbsolute(socketPath) || socketPath.includes("\0")) {
  fail("usage: socket-proxy.js <absolute-socket-path>");
  process.exit(1);
}

let finished = false;
let ready = false;

function finish(code = 0) {
  if (finished) return;
  finished = true;
  process.exitCode = code;
  socket.destroy();
  if (ready) process.stdout.end();
  process.exit(code);
}

const socket = net.createConnection({ path: socketPath });

socket.once("connect", () => {
  ready = true;
  // Backpressure: pause stdin while the socket write buffer is full.
  socket.on("drain", () => process.stdin.resume());
  process.stdout.write(READY, () => {
    process.stdin.pipe(socket, { end: false });
    socket.pipe(process.stdout, { end: false });
  });
});

socket.on("error", (error) => {
  fail(error.message);
  finish(1);
});
socket.on("close", () => finish(0));

process.stdin.on("end", () => socket.end());
process.stdin.on("error", (error) => fail(`stdin: ${error.message}`));
process.stdout.on("error", () => finish(1));

for (const signal of ["SIGTERM", "SIGINT", "SIGHUP"]) {
  process.on(signal, () => finish(0));
}
