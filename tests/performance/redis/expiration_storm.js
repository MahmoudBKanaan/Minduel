/**
 * Redis expiration storm (ticket 2248).
 *
 * Expires a launch-scale queue population within a narrow window and verifies
 * bounded command latency and process memory growth (client-side RSS heuristic).
 *
 * KB §30.1 / §30.5:
 *   - Peak queue 10,000; hot partition 5,000
 *   - Heartbeat / membership TTL expiry storms must not unbounded-latency Redis
 *
 * Synthetic keys: minduel:perf:expstorm:*
 *
 * Usage:
 *   node expiration_storm.js --dry-run
 *   node expiration_storm.js --population 10000 --ttl-sec 2 --window-sec 3
 */

"use strict";

const net = require("net");
const { URL } = require("url");

const KEY_PREFIX = "minduel:perf:expstorm:";
const DEFAULT_POPULATION = Number(process.env.MINDUEL_PERF_QUEUE_TOTAL || 10000);
const DEFAULT_HOT = Number(process.env.MINDUEL_PERF_QUEUE_HOT || 5000);

/** @param {string} host */
function isProductionRedisHost(host) {
  const h = String(host || "").toLowerCase();
  if (!h || h === "localhost" || h === "127.0.0.1") return false;
  if (["staging", "dev", "test", "sandbox"].some((x) => h.includes(x))) return false;
  return h.includes("prod") || h.includes("production");
}

/**
 * Plan keys for hot + cold partitions.
 * @param {number} population
 * @param {number} hotSize
 */
function planKeyset(population, hotSize) {
  if (population < 1) throw new Error("population must be >= 1");
  if (hotSize < 1 || hotSize > population) throw new Error("hotSize out of range");
  const keys = [];
  for (let i = 0; i < population; i++) {
    const partition = i < hotSize ? "hot" : "cold";
    keys.push(`${KEY_PREFIX}${partition}:member:${i}`);
  }
  return {
    population,
    hotSize,
    coldSize: population - hotSize,
    keys,
    queueKey: `${KEY_PREFIX}queue:en:RANDOM:hot`,
  };
}

/**
 * Pass/fail budgets for storm verification.
 */
const BUDGETS = {
  /** p95 SET/EXPIRE latency during seed (ms) */
  seedP95Ms: 50,
  /** p95 GET/ZCARD during expiry window (ms) */
  stormP95Ms: 100,
  /** max client RSS growth (bytes) during storm */
  maxRssGrowthBytes: 256 * 1024 * 1024,
  /** max fraction of ops that may fail */
  maxErrorRate: 0.01,
};

function percentile(sorted, p) {
  if (!sorted.length) return Infinity;
  const idx = Math.min(sorted.length - 1, Math.ceil(sorted.length * p) - 1);
  return sorted[idx];
}

function parseArgs(argv) {
  const out = {
    dryRun: false,
    population: DEFAULT_POPULATION,
    hot: DEFAULT_HOT,
    ttlSec: 2,
    windowSec: 3,
    redisUrl: process.env.MINDUEL_REDIS_URL || "redis://127.0.0.1:6379",
  };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === "--dry-run") out.dryRun = true;
    else if (a === "--population") out.population = Number(argv[++i]);
    else if (a === "--hot") out.hot = Number(argv[++i]);
    else if (a === "--ttl-sec") out.ttlSec = Number(argv[++i]);
    else if (a === "--window-sec") out.windowSec = Number(argv[++i]);
    else if (a === "--redis-url") out.redisUrl = argv[++i];
  }
  return out;
}

/** Minimal Redis RESP client (shared pattern with queue_benchmark). */
class RedisClient {
  constructor(urlString) {
    this.url = new URL(urlString);
    this.socket = null;
    this.buf = Buffer.alloc(0);
    this.queue = [];
  }

  connect() {
    return new Promise((resolve, reject) => {
      this.socket = net.createConnection(
        { host: this.url.hostname, port: Number(this.url.port || 6379) },
        () => resolve()
      );
      this.socket.on("data", (c) => this._onData(c));
      this.socket.on("error", reject);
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
    if (!this.buf.length) return undefined;
    const s = this.buf.toString("utf8");
    const end = s.indexOf("\r\n");
    if (end < 0) return undefined;
    if (s[0] === "+" || s[0] === ":") {
      const val = s[0] === ":" ? Number(s.slice(1, end)) : s.slice(1, end);
      this.buf = this.buf.slice(end + 2);
      return val;
    }
    if (s[0] === "-") {
      const msg = s.slice(1, end);
      this.buf = this.buf.slice(end + 2);
      return new Error(msg);
    }
    if (s[0] === "$") {
      const len = Number(s.slice(1, end));
      if (len === -1) {
        this.buf = this.buf.slice(end + 2);
        return null;
      }
      const start = end + 2;
      const stop = start + len;
      if (this.buf.length < stop + 2) return undefined;
      const val = this.buf.slice(start, stop).toString("utf8");
      this.buf = this.buf.slice(stop + 2);
      return val;
    }
    // skip complex types roughly
    this.buf = this.buf.slice(end + 2);
    return null;
  }

  command(args) {
    const body = args
      .map((a) => {
        const s = String(a);
        return `$${Buffer.byteLength(s)}\r\n${s}\r\n`;
      })
      .join("");
    const payload = `*${args.length}\r\n${body}`;
    return new Promise((resolve, reject) => {
      this.queue.push({ resolve, reject });
      this.socket.write(payload);
    });
  }
}

async function timed(fn) {
  const t0 = process.hrtime.bigint();
  try {
    const result = await fn();
    const ms = Number(process.hrtime.bigint() - t0) / 1e6;
    return { ok: true, ms, result };
  } catch (e) {
    const ms = Number(process.hrtime.bigint() - t0) / 1e6;
    return { ok: false, ms, error: String(e.message || e) };
  }
}

/**
 * Evaluate budgets against measured samples.
 * @param {{ seedLatencies: number[], stormLatencies: number[], errors: number, ops: number, rssGrowth: number }} m
 */
function evaluateBudgets(m, budgets = BUDGETS) {
  const seedSorted = m.seedLatencies.slice().sort((a, b) => a - b);
  const stormSorted = m.stormLatencies.slice().sort((a, b) => a - b);
  const seedP95 = percentile(seedSorted, 0.95);
  const stormP95 = percentile(stormSorted, 0.95);
  const errRate = m.ops ? m.errors / m.ops : 0;
  const violations = [];
  if (seedP95 > budgets.seedP95Ms) {
    violations.push(`seed_p95_ms=${seedP95.toFixed(2)} > ${budgets.seedP95Ms}`);
  }
  if (stormP95 > budgets.stormP95Ms) {
    violations.push(`storm_p95_ms=${stormP95.toFixed(2)} > ${budgets.stormP95Ms}`);
  }
  if (m.rssGrowth > budgets.maxRssGrowthBytes) {
    violations.push(`rss_growth=${m.rssGrowth} > ${budgets.maxRssGrowthBytes}`);
  }
  if (errRate > budgets.maxErrorRate) {
    violations.push(`error_rate=${errRate.toFixed(4)} > ${budgets.maxErrorRate}`);
  }
  return {
    ok: violations.length === 0,
    seedP95Ms: seedP95,
    stormP95Ms: stormP95,
    errorRate: errRate,
    rssGrowthBytes: m.rssGrowth,
    violations,
  };
}

async function runStorm(opts) {
  const allowProd =
    String(process.env.ALLOW_PRODUCTION_LOAD_TEST || "").toLowerCase() === "true";
  const url = new URL(opts.redisUrl);
  if (isProductionRedisHost(url.hostname) && !allowProd) {
    throw new Error("Refusing production Redis without ALLOW_PRODUCTION_LOAD_TEST=true");
  }

  const plan = planKeyset(opts.population, opts.hot);
  const client = new RedisClient(opts.redisUrl);
  await client.connect();
  if (url.password) {
    await client.command(["AUTH", decodeURIComponent(url.password)]);
  }

  const seedLatencies = [];
  const stormLatencies = [];
  let errors = 0;
  let ops = 0;
  const rss0 = process.memoryUsage().rss;

  // Seed with identical TTL so keys expire in a narrow window (expiration storm).
  const ttl = opts.ttlSec;
  for (let i = 0; i < plan.keys.length; i++) {
    const key = plan.keys[i];
    ops += 1;
    const r = await timed(() =>
      client.command(["SET", key, "1", "EX", String(ttl)])
    );
    seedLatencies.push(r.ms);
    if (!r.ok) errors += 1;
    // Also ZADD into hot queue for first hotSize members
    if (i < plan.hotSize) {
      ops += 1;
      const z = await timed(() =>
        client.command(["ZADD", plan.queueKey, String(Date.now() + i), `acct-${i}`])
      );
      seedLatencies.push(z.ms);
      if (!z.ok) errors += 1;
    }
  }
  // Align queue key expiry with members
  await client.command(["EXPIRE", plan.queueKey, String(ttl)]);

  // Probe during and after expiry window
  const deadline = Date.now() + opts.windowSec * 1000 + ttl * 1000;
  while (Date.now() < deadline) {
    ops += 1;
    const r = await timed(() => client.command(["ZCARD", plan.queueKey]));
    stormLatencies.push(r.ms);
    if (!r.ok) errors += 1;
    ops += 1;
    const g = await timed(() =>
      client.command(["GET", plan.keys[Math.floor(Math.random() * plan.keys.length)]])
    );
    stormLatencies.push(g.ms);
    if (!g.ok) errors += 1;
    await new Promise((res) => setTimeout(res, 20));
  }

  // Cleanup leftovers
  for (const key of plan.keys) {
    await client.command(["DEL", key]).catch(() => {});
  }
  await client.command(["DEL", plan.queueKey]).catch(() => {});
  client.close();

  const rss1 = process.memoryUsage().rss;
  const metrics = {
    seedLatencies,
    stormLatencies,
    errors,
    ops,
    rssGrowth: Math.max(0, rss1 - rss0),
  };
  const verdict = evaluateBudgets(metrics);
  return {
    ticket: "2248",
    kb: "30.1,30.5",
    population: plan.population,
    hotSize: plan.hotSize,
    ttlSec: ttl,
    windowSec: opts.windowSec,
    ...verdict,
    ops,
    errors,
  };
}

async function main() {
  const opts = parseArgs(process.argv.slice(2));
  if (opts.dryRun) {
    const plan = planKeyset(opts.population, opts.hot);
    const sample = evaluateBudgets({
      seedLatencies: [1, 2, 3, 4, 5],
      stormLatencies: [2, 3, 4, 5, 6],
      errors: 0,
      ops: 100,
      rssGrowth: 1024,
    });
    console.log(
      JSON.stringify(
        {
          ticket: "2248",
          dryRun: true,
          plan: {
            population: plan.population,
            hotSize: plan.hotSize,
            coldSize: plan.coldSize,
            keyCount: plan.keys.length,
          },
          budgets: BUDGETS,
          sampleVerdictOk: sample.ok,
        },
        null,
        2
      )
    );
    return;
  }
  const report = await runStorm(opts);
  console.log(JSON.stringify(report, null, 2));
  if (!report.ok) process.exitCode = 1;
}

module.exports = {
  planKeyset,
  evaluateBudgets,
  isProductionRedisHost,
  BUDGETS,
  KEY_PREFIX,
  DEFAULT_POPULATION,
  DEFAULT_HOT,
};

if (require.main === module) {
  main().catch((e) => {
    console.error(e);
    process.exit(1);
  });
}
