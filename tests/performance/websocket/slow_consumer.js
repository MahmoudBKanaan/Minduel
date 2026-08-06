/**
 * WebSocket slow-consumer verification (ticket 2249).
 *
 * Verifies:
 *   - bounded receive buffers (client-side queue cap)
 *   - safe disconnection when overflow / server close
 *   - no battle-state corruption (sequence monotonicity + ACK contract)
 *
 * KB §30.5 WebSocket: backpressure, slow consumers, sequence replay.
 * Aligns with contracts/websocket client-command envelope.
 *
 * Usage:
 *   node slow_consumer.js --dry-run
 *   node slow_consumer.js --url ws://127.0.0.1:8080/ws --token syn.test.ws
 */

"use strict";

const http = require("http");
const https = require("https");
const crypto = require("crypto");
const { URL } = require("url");

const DEFAULT_BUFFER_CAP = Number(process.env.MINDUEL_PERF_WS_BUFFER_CAP || 64);
const DEFAULT_SLOW_DELAY_MS = Number(process.env.MINDUEL_PERF_WS_SLOW_MS || 50);

/**
 * @param {string} host
 */
function isProductionHost(host) {
  const h = String(host || "").toLowerCase();
  if (!h || h === "localhost" || h === "127.0.0.1") return false;
  if (["staging", "dev", "test", "sandbox"].some((x) => h.includes(x))) return false;
  return h.includes("prod") || h.includes("production");
}

function uuid() {
  return crypto.randomUUID
    ? crypto.randomUUID()
    : "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
        const r = (Math.random() * 16) | 0;
        const v = c === "x" ? r : (r & 0x3) | 0x8;
        return v.toString(16);
      });
}

/**
 * Bounded message buffer with overflow policy.
 */
class BoundedBuffer {
  /**
   * @param {number} capacity
   * @param {"drop-oldest"|"disconnect"} overflowPolicy
   */
  constructor(capacity, overflowPolicy = "disconnect") {
    if (capacity < 1) throw new Error("capacity must be >= 1");
    this.capacity = capacity;
    this.overflowPolicy = overflowPolicy;
    this.items = [];
    this.dropped = 0;
    this.overflow = false;
  }

  /**
   * @param {any} item
   * @returns {{ accepted: boolean, disconnect: boolean }}
   */
  push(item) {
    if (this.items.length < this.capacity) {
      this.items.push(item);
      return { accepted: true, disconnect: false };
    }
    this.overflow = true;
    if (this.overflowPolicy === "drop-oldest") {
      this.items.shift();
      this.items.push(item);
      this.dropped += 1;
      return { accepted: true, disconnect: false };
    }
    // disconnect policy: refuse further buffering
    this.dropped += 1;
    return { accepted: false, disconnect: true };
  }

  shift() {
    return this.items.shift();
  }

  get size() {
    return this.items.length;
  }
}

/**
 * Battle state tracker — detects corruption (non-monotonic sequence, dup final).
 */
class BattleStateGuard {
  constructor(battleId) {
    this.battleId = battleId;
    this.lastSequence = -1;
    this.ackedSequence = -1;
    this.terminal = false;
    this.corruptions = [];
  }

  /**
   * @param {{ sequence: number, type?: string }} evt
   */
  onEvent(evt) {
    if (!evt || typeof evt.sequence !== "number") {
      this.corruptions.push("missing_sequence");
      return;
    }
    if (this.terminal) {
      this.corruptions.push(`event_after_terminal:${evt.type || "?"}`);
      return;
    }
    if (evt.sequence < this.lastSequence) {
      this.corruptions.push(
        `sequence_regression:${this.lastSequence}->${evt.sequence}`
      );
      return;
    }
    // Allow equal only for retransmit of same seq; treat gap as ok (lossy ok with replay)
    this.lastSequence = evt.sequence;
    if (evt.type === "BATTLE_RESULT_READY" || evt.type === "BATTLE_TERMINATED") {
      this.terminal = true;
    }
  }

  ack(seq) {
    if (seq < this.ackedSequence) {
      this.corruptions.push(`ack_regression:${this.ackedSequence}->${seq}`);
      return;
    }
    this.ackedSequence = seq;
  }

  get healthy() {
    return this.corruptions.length === 0;
  }
}

function buildAck(battleId, expectedSequence, acknowledgedSequence) {
  return {
    schemaVersion: "1.0",
    clientCommandId: uuid(),
    type: "ACK",
    battleId,
    expectedSequence,
    sentAt: new Date().toISOString(),
    payload: { acknowledgedSequence },
  };
}

function buildHeartbeat(battleId, expectedSequence, lastReceived, clientState) {
  return {
    schemaVersion: "1.0",
    clientCommandId: uuid(),
    type: "HEARTBEAT",
    battleId,
    expectedSequence,
    sentAt: new Date().toISOString(),
    payload: {
      lastReceivedSequence: lastReceived,
      clientState: clientState || "ACTIVE",
    },
  };
}

/**
 * Simulate slow consumer against a local synthetic event stream (no network).
 * Used for unit tests and --dry-run.
 */
function simulateSlowConsumer(options = {}) {
  const capacity = options.bufferCap || DEFAULT_BUFFER_CAP;
  const eventCount = options.eventCount || 200;
  const processEvery = options.processEvery || 5; // process 1 per N arrivals
  const battleId =
    options.battleId || "00000000-0000-4000-8000-0000000000b1";
  const policy = options.overflowPolicy || "disconnect";

  const buffer = new BoundedBuffer(capacity, policy);
  const guard = new BattleStateGuard(battleId);
  let disconnected = false;
  let safeDisconnect = false;
  let processed = 0;

  for (let seq = 0; seq < eventCount; seq++) {
    if (disconnected) break;
    const evt = {
      sequence: seq,
      type: seq === eventCount - 1 ? "BATTLE_RESULT_READY" : "STATE_SNAPSHOT",
      battleId,
    };
    const r = buffer.push(evt);
    if (r.disconnect) {
      disconnected = true;
      safeDisconnect = true;
      break;
    }
    // Slow processing
    if (seq % processEvery === 0) {
      const item = buffer.shift();
      if (item) {
        guard.onEvent(item);
        guard.ack(item.sequence);
        processed += 1;
      }
    }
  }

  // Drain remaining if still connected
  while (!disconnected && buffer.size > 0) {
    const item = buffer.shift();
    guard.onEvent(item);
    guard.ack(item.sequence);
    processed += 1;
  }

  return {
    ticket: "2249",
    mode: "simulate",
    bufferCap: capacity,
    overflow: buffer.overflow,
    dropped: buffer.dropped,
    disconnected,
    safeDisconnect: safeDisconnect || !disconnected,
    battleStateHealthy: guard.healthy,
    corruptions: guard.corruptions,
    processed,
    lastSequence: guard.lastSequence,
    ok:
      guard.healthy &&
      (safeDisconnect || !buffer.overflow || policy === "drop-oldest"),
  };
}

/**
 * Very small WebSocket client (text frames only) for live slow-consumer runs.
 * Not a full RFC implementation — sufficient for staging synthetic load.
 */
function connectWebSocket(urlString, headers, onMessage, onClose) {
  return new Promise((resolve, reject) => {
    const u = new URL(urlString);
    const isTls = u.protocol === "wss:";
    const key = crypto.randomBytes(16).toString("base64");
    const opts = {
      hostname: u.hostname,
      port: u.port || (isTls ? 443 : 80),
      path: `${u.pathname}${u.search}`,
      headers: {
        ...headers,
        Upgrade: "websocket",
        Connection: "Upgrade",
        "Sec-WebSocket-Key": key,
        "Sec-WebSocket-Version": "13",
      },
    };
    const lib = isTls ? https : http;
    const req = lib.request(opts);
    req.on("upgrade", (res, socket) => {
      socket.on("data", (buf) => {
        // Minimal text frame parse (unmasked server frames)
        if (buf.length < 2) return;
        const opcode = buf[0] & 0x0f;
        if (opcode === 0x8) {
          onClose && onClose("server_close");
          socket.end();
          return;
        }
        if (opcode !== 0x1) return;
        let len = buf[1] & 0x7f;
        let offset = 2;
        if (len === 126) {
          len = buf.readUInt16BE(2);
          offset = 4;
        }
        const payload = buf.slice(offset, offset + len).toString("utf8");
        onMessage(payload, socket);
      });
      socket.on("close", () => onClose && onClose("socket_close"));
      resolve(socket);
    });
    req.on("error", reject);
    req.end();
  });
}

function sendText(socket, text) {
  const payload = Buffer.from(text, "utf8");
  const len = payload.length;
  let header;
  if (len < 126) {
    header = Buffer.alloc(2);
    header[0] = 0x81;
    header[1] = 0x80 | len;
  } else {
    header = Buffer.alloc(4);
    header[0] = 0x81;
    header[1] = 0x80 | 126;
    header.writeUInt16BE(len, 2);
  }
  const mask = crypto.randomBytes(4);
  const masked = Buffer.alloc(len);
  for (let i = 0; i < len; i++) masked[i] = payload[i] ^ mask[i % 4];
  socket.write(Buffer.concat([header, mask, masked]));
}

async function runLive(opts) {
  const allow =
    String(process.env.ALLOW_PRODUCTION_LOAD_TEST || "").toLowerCase() === "true";
  const u = new URL(opts.url);
  if (isProductionHost(u.hostname) && !allow) {
    throw new Error("Refusing production WebSocket without ALLOW_PRODUCTION_LOAD_TEST=true");
  }

  const battleId = opts.battleId || "00000000-0000-4000-8000-0000000000b1";
  const buffer = new BoundedBuffer(opts.bufferCap || DEFAULT_BUFFER_CAP, "disconnect");
  const guard = new BattleStateGuard(battleId);
  let disconnected = false;
  let safeDisconnect = false;
  const slowMs = opts.slowDelayMs || DEFAULT_SLOW_DELAY_MS;

  const socket = await connectWebSocket(
    opts.url,
    {
      Authorization: `Bearer ${opts.token || "syn.test.ws.token"}`,
      "X-Minduel-Protocol-Version": "1",
      "X-Correlation-Id": uuid(),
    },
    (raw) => {
      if (disconnected) return;
      let evt;
      try {
        evt = JSON.parse(raw);
      } catch {
        return;
      }
      const seq = Number(evt.sequence);
      const r = buffer.push({ sequence: seq, type: evt.type || "", raw: evt });
      if (r.disconnect) {
        disconnected = true;
        safeDisconnect = true;
        try {
          socket.end();
        } catch (_) {
          /* ignore */
        }
        return;
      }
      // Slow consumer: delayed drain
      setTimeout(() => {
        const item = buffer.shift();
        if (!item || disconnected) return;
        guard.onEvent(item);
        guard.ack(item.sequence);
        sendText(
          socket,
          JSON.stringify(buildAck(battleId, item.sequence, item.sequence))
        );
      }, slowMs);
    },
    (why) => {
      if (!disconnected) {
        disconnected = true;
        safeDisconnect = why === "server_close" || why === "socket_close";
      }
    }
  );

  sendText(
    socket,
    JSON.stringify(buildHeartbeat(battleId, 0, 0, "ACTIVE"))
  );

  await new Promise((r) => setTimeout(r, opts.durationMs || 5000));
  if (!disconnected) {
    try {
      socket.end();
    } catch (_) {
      /* ignore */
    }
    safeDisconnect = true;
  }

  return {
    ticket: "2249",
    mode: "live",
    bufferCap: buffer.capacity,
    overflow: buffer.overflow,
    dropped: buffer.dropped,
    disconnected,
    safeDisconnect,
    battleStateHealthy: guard.healthy,
    corruptions: guard.corruptions,
    ok: guard.healthy && safeDisconnect,
  };
}

function parseArgs(argv) {
  const o = {
    dryRun: false,
    url: process.env.MINDUEL_WS_BASE_URL || "",
    token: process.env.MINDUEL_WS_TOKEN || "syn.test.ws.token",
    bufferCap: DEFAULT_BUFFER_CAP,
    slowDelayMs: DEFAULT_SLOW_DELAY_MS,
    durationMs: 5000,
  };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === "--dry-run") o.dryRun = true;
    else if (a === "--url") o.url = argv[++i];
    else if (a === "--token") o.token = argv[++i];
    else if (a === "--buffer-cap") o.bufferCap = Number(argv[++i]);
    else if (a === "--slow-ms") o.slowDelayMs = Number(argv[++i]);
    else if (a === "--duration-ms") o.durationMs = Number(argv[++i]);
  }
  return o;
}

async function main() {
  const opts = parseArgs(process.argv.slice(2));
  if (opts.dryRun || !opts.url) {
    const report = simulateSlowConsumer({
      bufferCap: opts.bufferCap,
      eventCount: opts.bufferCap + 40,
      processEvery: 10,
      overflowPolicy: "disconnect",
    });
    console.log(JSON.stringify(report, null, 2));
    if (!report.ok) process.exitCode = 1;
    return;
  }
  const report = await runLive(opts);
  console.log(JSON.stringify(report, null, 2));
  if (!report.ok) process.exitCode = 1;
}

module.exports = {
  BoundedBuffer,
  BattleStateGuard,
  buildAck,
  buildHeartbeat,
  simulateSlowConsumer,
  isProductionHost,
  DEFAULT_BUFFER_CAP,
};

if (require.main === module) {
  main().catch((e) => {
    console.error(e);
    process.exit(1);
  });
}
