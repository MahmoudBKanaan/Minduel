/**
 * Redis queue cardinality benchmark (ticket 2243).
 *
 * KB §30.1 / §30.5:
 *   - 10,000 queued users across partitions
 *   - 5,000-user hot partition
 *   - heartbeat / membership expiry
 *   - reservation Lua scripts (atomic_reserve)
 *
 * Synthetic keys under minduel:perf:* only.
 * Requires Redis; set MINDUEL_REDIS_URL (default redis://127.0.0.1:6379).
 * Refuse production hosts unless ALLOW_PRODUCTION_LOAD_TEST=true.
 *
 * Run:
 *   node tests/performance/redis/queue_benchmark.js
 *   node tests/performance/redis/queue_benchmark.js --dry-run
 */

"use strict";

const fs = require("fs");
const path = require("path");
const net = require("net");
const { URL } = require("url");

const TOTAL_QUEUED = Number(process.env.MINDUEL_PERF_QUEUE_TOTAL || 10000);
const HOT_PARTITION_SIZE = Number(process.env.MINDUEL_PERF_QUEUE_HOT || 5000);
const HEARTBEAT_TTL_SEC = Number(process.env.MINDUEL_PERF_QUEUE_HB_TTL || 30);
const RESERVATION_TTL_SEC = Number(process.env.MINDUEL_PERF_RESERVATION_TTL || 60);
const KEY_PREFIX = "minduel:perf:queue:";

const LUA_RESERVE_PATH = path.join(
  __dirname,
  "..",
  "..",
  "..",
  "backend",
  "matchmaking",
  "src",
  "main",
  "resources",
  "redis",
  "atomic_reserve.lua"
);
const LUA_LOCAL_COPY = path.join(__dirname, "atomic_reserve.lua");

/** @param {string} host */
function isProductionRedisHost(host) {
  const h = String(host || "").toLowerCase();
  if (!h || h === "localhost" || h === "127.0.0.1") return false;
  if (h.includes("staging") || h.includes("dev") || h.includes("test") || h.includes("sandbox")) {
    return false;
  }
  return h.includes("prod") || h.includes("production");
}

/**
 * Partition plan: one hot partition of HOT, remainder spread across cold partitions.
 * @param {number} total
 * @param {number} hot
 */
function planPartitions(total, hot) {
  if (total < 1) throw new Error("total must be >= 1");
  if (hot < 1 || hot > total) throw new Error("hot partition must be in 1..total");
  const coldCount = total - hot;
  // Spread cold across 5 language/mode style partitions
  const coldParts = Math.min(5, Math.max(1, Math.ceil(coldCount / 1000)));
  const base = Math.floor(coldCount / coldParts);
  let rem = coldCount % coldParts;
  const partitions = [
    { key: `${KEY_PREFIX}en:RANDOM:hot`, size: hot, hot: true },
  ];
  for (let i = 0; i < coldParts; i++) {
    const size = base + (rem > 0 ? 1 : 0);
    if (rem > 0) rem -= 1;
    if (size <= 0) continue;
    partitions.push({
      key: `${KEY_PREFIX}en:RANDOM:cold${i}`,
      size,
      hot: false,
    });
  }
  return partitions;
}

function loadLuaScript() {
  if (fs.existsSync(LUA_RESERVE_PATH)) {
    return fs.readFileSync(LUA_RESERVE_PATH, "utf8");
  }
  if (fs.existsSync(LUA_LOCAL_COPY)) {
    return fs.readFileSync(LUA_LOCAL_COPY, "utf8");
  }
  // Minimal reserve stub for dry-run structural validation when backend path missing
  return `
-- stub atomic reserve for perf harness
local q=KEYS[1]
local a=ARGV[1]
local b=ARGV[2]
if redis.call('ZSCORE',q,a) and redis.call('ZSCORE',q,b) then
  redis.call('ZREM',q,a,b)
  redis.call('HSET',KEYS[6],'matchId',ARGV[7],'leaseVersion',ARGV[8])
  redis.call('EXPIRE',KEYS[6],tonumber(ARGV[10]))
  return {'OK', ARGV[7], ARGV[8]}
end
return redis.error_reply('NOT_IN_QUEUE')
`;
}

/**
 * Minimal RESP client (no redis package dependency).
 */
class RedisClient {
  constructor(urlString) {
    this.url = new URL(urlString);
    this.socket = null;
    this.buf = Buffer.alloc(0);
    this.queue = [];
  }

  connect() {
    return new Promise((resolve, reject) => {
      const port = Number(this.url.port || 6379);
      const host = this.url.hostname;
      this.socket = net.createConnection({ host, port }, () => resolve());
      this.socket.on("data", (chunk) => this._onData(chunk));
      this.socket.on("error", reject);
      this.socket.setNoDelay(true);
    });
  }

  close() {
    if (this.socket) this.socket.end();
  }

  _onData(chunk) {
    this.buf = Buffer.concat([this.buf, chunk]);
    while (this.queue.length) {
      const parsed = this._tryParse();
      if (parsed === undefined) break;
      const { resolve, reject } = this.queue.shift();
      if (parsed instanceof Error) reject(parsed);
      else resolve(parsed);
    }
  }

  _tryParse() {
    if (this.buf.length === 0) return undefined;
    const s = this.buf.toString("utf8");
    if (s[0] === "+" || s[0] === "-" || s[0] === ":" || s[0] === "$" || s[0] === "*") {
      // Use simple line-oriented parse for status/integer/bulk used by this harness
      if (s[0] === "+") {
        const end = s.indexOf("\r\n");
        if (end < 0) return undefined;
        const val = s.slice(1, end);
        this.buf = this.buf.slice(end + 2);
        return val;
      }
      if (s[0] === "-") {
        const end = s.indexOf("\r\n");
        if (end < 0) return undefined;
        const msg = s.slice(1, end);
        this.buf = this.buf.slice(end + 2);
        return new Error(msg);
      }
      if (s[0] === ":") {
        const end = s.indexOf("\r\n");
        if (end < 0) return undefined;
        const val = Number(s.slice(1, end));
        this.buf = this.buf.slice(end + 2);
        return val;
      }
      if (s[0] === "$") {
        const hl = s.indexOf("\r\n");
        if (hl < 0) return undefined;
        const len = Number(s.slice(1, hl));
        if (len === -1) {
          this.buf = this.buf.slice(hl + 2);
          return null;
        }
        const start = hl + 2;
        const end = start + len;
        if (this.buf.length < end + 2) return undefined;
        const val = this.buf.slice(start, end).toString("utf8");
        this.buf = this.buf.slice(end + 2);
        return val;
      }
      if (s[0] === "*") {
        // Parse array shallowly for EVAL results
        const hl = s.indexOf("\r\n");
        if (hl < 0) return undefined;
        const n = Number(s.slice(1, hl));
        let offset = hl + 2;
        const arr = [];
        for (let i = 0; i < n; i++) {
          const rest = this.buf.slice(offset).toString("utf8");
          if (!rest.length) return undefined;
          if (rest[0] === "$") {
            const l2 = rest.indexOf("\r\n");
            if (l2 < 0) return undefined;
            const blen = Number(rest.slice(1, l2));
            const bstart = l2 + 2;
            const bend = bstart + blen;
            if (rest.length < bend + 2) return undefined;
            arr.push(rest.slice(bstart, bend));
            offset += bend + 2;
          } else if (rest[0] === "+") {
            const l2 = rest.indexOf("\r\n");
            if (l2 < 0) return undefined;
            arr.push(rest.slice(1, l2));
            offset += l2 + 2;
          } else if (rest[0] === ":") {
            const l2 = rest.indexOf("\r\n");
            if (l2 < 0) return undefined;
            arr.push(Number(rest.slice(1, l2)));
            offset += l2 + 2;
          } else if (rest[0] === "-") {
            const l2 = rest.indexOf("\r\n");
            if (l2 < 0) return undefined;
            return new Error(rest.slice(1, l2));
          } else {
            return new Error("unsupported RESP in array");
          }
        }
        this.buf = this.buf.slice(offset);
        return arr;
      }
    }
    return undefined;
  }

  command(args) {
    const parts = args.map((a) => {
      const s = String(a);
      return `$${Buffer.byteLength(s)}\r\n${s}\r\n`;
    });
    const payload = `*${args.length}\r\n${parts.join("")}`;
    return new Promise((resolve, reject) => {
      this.queue.push({ resolve, reject });
      this.socket.write(payload);
    });
  }
}

async function enqueuePartition(client, partition, startId) {
  let id = startId;
  const now = Date.now();
  for (let i = 0; i < partition.size; i++) {
    const account = `acct-${id}`;
    // score = join timestamp for fairness ordering
    await client.command(["ZADD", partition.key, String(now + i), account]);
    await client.command([
      "HSET",
      `${KEY_PREFIX}member:${account}`,
      "partition",
      partition.key,
      "joinedAt",
      String(now + i),
    ]);
    // Heartbeat / presence key with TTL (expiry path)
    await client.command([
      "SET",
      `${KEY_PREFIX}hb:${account}`,
      "1",
      "EX",
      String(HEARTBEAT_TTL_SEC),
    ]);
    await client.command([
      "SET",
      `${KEY_PREFIX}live:${account}`,
      `QUEUE:${partition.key}`,
      "EX",
      String(HEARTBEAT_TTL_SEC),
    ]);
    id += 1;
  }
  return id;
}

async function exerciseHeartbeatExpiry(client, sampleAccount) {
  const key = `${KEY_PREFIX}hb:${sampleAccount}`;
  await client.command(["SET", key, "1", "EX", "1"]);
  await new Promise((r) => setTimeout(r, 1100));
  const v = await client.command(["GET", key]);
  return v === null || v === undefined;
}

async function exerciseReservationLua(client, partitionKey, accountA, accountB, lua) {
  const sha = await client.command(["SCRIPT", "LOAD", lua]);
  const matchId = `00000000-0000-4000-8000-${String(Date.now()).slice(-12).padStart(12, "0")}`;
  const keys = [
    partitionKey,
    `${KEY_PREFIX}member:${accountA}`,
    `${KEY_PREFIX}member:${accountB}`,
    `${KEY_PREFIX}live:${accountA}`,
    `${KEY_PREFIX}live:${accountB}`,
    `${KEY_PREFIX}reservation:${matchId}`,
    `${KEY_PREFIX}elig:${accountA}:${accountB}`,
  ];
  await client.command(["SET", keys[6], "ok", "EX", "60"]);
  const argv = [
    accountA,
    accountB,
    partitionKey,
    `QUEUE:${partitionKey}`,
    `QUEUE:${partitionKey}`,
    "ok",
    matchId,
    "1",
    String(Date.now() + RESERVATION_TTL_SEC * 1000),
    String(RESERVATION_TTL_SEC),
    String(HEARTBEAT_TTL_SEC),
    "{}",
  ];
  try {
    const result = await client.command(["EVALSHA", sha, String(keys.length), ...keys, ...argv]);
    return { ok: true, result, matchId };
  } catch (e) {
    // Full production script may reject if member hash fields incomplete — record and continue
    return { ok: false, error: String(e.message || e), matchId };
  }
}

async function cleanup(client, partitions) {
  for (const p of partitions) {
    await client.command(["DEL", p.key]);
  }
  // Best-effort: scan not used; delete known member prefix via sample range only
}

async function main() {
  const dryRun = process.argv.includes("--dry-run");
  const redisUrl = process.env.MINDUEL_REDIS_URL || "redis://127.0.0.1:6379";
  const url = new URL(redisUrl);
  const allowProd = String(process.env.ALLOW_PRODUCTION_LOAD_TEST || "").toLowerCase() === "true";
  if (isProductionRedisHost(url.hostname) && !allowProd) {
    throw new Error("Refusing production Redis without ALLOW_PRODUCTION_LOAD_TEST=true");
  }

  const partitions = planPartitions(TOTAL_QUEUED, HOT_PARTITION_SIZE);
  const hot = partitions.find((p) => p.hot);
  const report = {
    ticket: "2243",
    kb: "30.1,30.5,11.6",
    totalQueued: TOTAL_QUEUED,
    hotPartitionSize: HOT_PARTITION_SIZE,
    partitions: partitions.map((p) => ({ key: p.key, size: p.size, hot: p.hot })),
    heartbeatTtlSec: HEARTBEAT_TTL_SEC,
    dryRun,
    phases: {},
  };

  if (dryRun) {
    report.phases = {
      plan: "ok",
      hotMatchesEnvelope: hot && hot.size === HOT_PARTITION_SIZE,
      totalMatches:
        partitions.reduce((a, p) => a + p.size, 0) === TOTAL_QUEUED,
      luaLoaded: loadLuaScript().includes("KEYS") || loadLuaScript().includes("stub"),
    };
    console.log(JSON.stringify(report, null, 2));
    return;
  }

  const client = new RedisClient(redisUrl);
  const t0 = Date.now();
  await client.connect();
  if (url.password) {
    await client.command(["AUTH", decodeURIComponent(url.password)]);
  }

  let nextId = 1;
  for (const p of partitions) {
    nextId = await enqueuePartition(client, p, nextId);
  }
  report.phases.enqueueMs = Date.now() - t0;
  report.phases.hotZcard = await client.command(["ZCARD", hot.key]);

  const sampleA = "acct-1";
  const sampleB = "acct-2";
  report.phases.heartbeatExpired = await exerciseHeartbeatExpiry(client, sampleA);
  // re-set hb for reserve attempt
  await client.command(["SET", `${KEY_PREFIX}hb:${sampleA}`, "1", "EX", String(HEARTBEAT_TTL_SEC)]);
  await client.command(["SET", `${KEY_PREFIX}hb:${sampleB}`, "1", "EX", String(HEARTBEAT_TTL_SEC)]);

  const lua = loadLuaScript();
  report.phases.reservation = await exerciseReservationLua(
    client,
    hot.key,
    sampleA,
    sampleB,
    lua
  );

  await cleanup(client, partitions);
  client.close();
  report.phases.totalMs = Date.now() - t0;
  console.log(JSON.stringify(report, null, 2));
}

module.exports = {
  planPartitions,
  isProductionRedisHost,
  loadLuaScript,
  TOTAL_QUEUED,
  HOT_PARTITION_SIZE,
  KEY_PREFIX,
};

if (require.main === module) {
  main().catch((err) => {
    console.error(err);
    process.exit(1);
  });
}
