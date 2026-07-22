import {mkdir, writeFile} from "node:fs/promises";
import {performance} from "node:perf_hooks";
import {dirname, resolve} from "node:path";

const options = Object.fromEntries(process.argv.slice(2).reduce((pairs, value, index, values) => {
  if (value.startsWith("--")) pairs.push([value.slice(2), values[index + 1]]);
  return pairs;
}, []));
const target = new URL(options.target);
const requestsPerSecond = Number(options.rps);
const durationSeconds = Number(options.duration);
const concurrency = Number(options.concurrency);
const baselineP95 = Number(options["baseline-p95"]);
if (target.protocol !== "https:" || !target.hostname.includes("staging") || /prod(uction)?/i.test(target.hostname)) throw new Error("Only an explicit HTTPS staging target is permitted");
if (!(requestsPerSecond > 0 && requestsPerSecond <= 5 && durationSeconds >= 10 && durationSeconds <= 120 && concurrency >= 1 && concurrency <= 4 && baselineP95 > 0)) throw new Error("Unsafe or incomplete controlled-load parameters");

const total = requestsPerSecond * durationSeconds;
const latencies = [];
const failures = [];
const initialRss = process.memoryUsage().rss;
let next = performance.now();
const pending = new Set();
for (let index = 0; index < total; index += 1) {
  const delay = Math.max(0, next - performance.now());
  if (delay) await new Promise((done) => setTimeout(done, delay));
  next += 1000 / requestsPerSecond;
  const request = (async () => {
    const started = performance.now();
    try {
      const response = await fetch(target, {headers: {"X-Correlation-Id": crypto.randomUUID()}, signal: AbortSignal.timeout(5000)});
      latencies.push(performance.now() - started);
      if (!response.ok) failures.push({index, status: response.status});
      await response.arrayBuffer();
    } catch (error) {
      failures.push({index, error: error instanceof Error ? error.name : "request-failed"});
    }
  })().finally(() => pending.delete(request));
  pending.add(request);
  if (pending.size >= concurrency) await Promise.race(pending);
}
await Promise.all(pending);
latencies.sort((left, right) => left - right);
const percentile = (value) => latencies[Math.min(latencies.length - 1, Math.ceil(latencies.length * value) - 1)] ?? Infinity;
const p95 = percentile(0.95);
const p99 = percentile(0.99);
const rssGrowthBytes = Math.max(0, process.memoryUsage().rss - initialRss);
const regressionLimit = Math.min(300, baselineP95 * 1.2);
const passed = failures.length === 0 && latencies.length === total && p95 <= regressionLimit && p99 <= 800 && rssGrowthBytes <= 64 * 1024 * 1024;
const report = {target: target.origin + target.pathname, requestsPerSecond, durationSeconds, concurrency, total, successful: total - failures.length, failures, latencyMs: {p50: percentile(0.5), p95, p99, baselineP95, regressionLimit}, loadGenerator: {rssGrowthBytes}, outcome: passed ? "PASS" : "FAIL"};
const output = resolve(options.output);
await mkdir(dirname(output), {recursive: true});
await writeFile(output, JSON.stringify(report, null, 2) + "\n", "utf8");
if (!passed) process.exitCode = 1;
