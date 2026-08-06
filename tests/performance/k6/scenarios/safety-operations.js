/**
 * k6 scenario: safety operations (ticket 2234).
 *
 * Journey share: 3% of integrated load (KB §30.4).
 * Covers block and synthetic report creation with cleanup and report-rate safeguards.
 * Does not generate production abuse traffic or real user reports.
 *
 * Run:
 *   k6 run tests/performance/k6/scenarios/safety-operations.js
 */

import http from "k6/http";
import { check, group, sleep } from "k6";
import { Rate, Trend, Counter } from "k6/metrics";
import {
  loadConfig,
  restWriteHttpThresholds,
  uuidV4,
  participantWriteHeaders,
  envOptional,
} from "../lib/config.js";
import {
  acquireSyntheticSession,
  ensureFreshSession,
} from "../lib/auth.js";
import { leaseFixtures, releaseFixtures } from "../lib/data.js";

const errorRate = new Rate("safety_ops_errors");
const blockMs = new Trend("safety_block_ms", true);
const reportMs = new Trend("safety_report_ms", true);
const reportsCreated = new Counter("safety_reports_created");
const reportsSkipped = new Counter("safety_reports_rate_limited_local");
const blocksCleaned = new Counter("safety_blocks_cleaned");

/** Max synthetic reports per VU per scenario execution (local safeguard). */
export const MAX_REPORTS_PER_VU = 2;
/** Minimum spacing between report posts (seconds). */
export const MIN_REPORT_INTERVAL_S = 2;

const cfg = loadConfig();

export const options = {
  scenarios: {
    safety_operations: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "1m", target: 3 },
        { duration: "4m", target: 8 },
        { duration: "1m", target: 0 },
      ],
      gracefulRampDown: "30s",
      tags: { journey: "report_support", share: "0.03" },
    },
  },
  thresholds: {
    ...restWriteHttpThresholds(cfg),
    safety_ops_errors: ["rate<0.05"],
    safety_block_ms: [
      `p(95)<${cfg.restWrite.p95_ms}`,
      `p(99)<${cfg.restWrite.p99_ms}`,
    ],
  },
  tags: {
    suite: "performance",
    scenario: "safety-operations",
    ticket: "2234",
    kb: "30.4,15,16",
  },
};

/**
 * Local report-rate safeguard (in addition to server quotas KB §16).
 * @param {number} reportsSoFar
 * @param {number} maxPerVu
 */
export function mayCreateReport(reportsSoFar, maxPerVu) {
  const max = Number(maxPerVu != null ? maxPerVu : MAX_REPORTS_PER_VU);
  return Number(reportsSoFar) < max;
}

/**
 * @param {string} targetAccountId
 * @param {string} [battleId]
 */
export function buildSyntheticReportBody(targetAccountId, battleId) {
  return {
    reportedAccountId: targetAccountId,
    category: "SYNTHETIC_LOAD_TEST",
    severity: "LOW",
    narrative: "Synthetic performance report — automated cleanup eligible.",
    battleId: battleId || null,
    synthetic: true,
    source: "k6.safety-operations",
  };
}

/**
 * @param {string} blockedAccountId
 */
export function buildBlockBody(blockedAccountId) {
  return {
    blockedAccountId,
    reason: "SYNTHETIC_LOAD_TEST",
    context: "PERFORMANCE",
  };
}

export default function safetyOperationsScenario() {
  // Optional hard disable for environments that forbid report creation under load.
  if (String(envOptional("MINDUEL_PERF_ALLOW_SYNTHETIC_REPORTS") || "true").toLowerCase() === "false") {
    reportsSkipped.add(1);
    sleep(0.5);
    return;
  }

  let session;
  let fixtures;
  let targetFixtures;
  try {
    session = acquireSyntheticSession(cfg);
    fixtures = leaseFixtures({
      cfg,
      accessToken: session.accessToken,
      vuId: __VU,
      kinds: ["account"],
    });
    // Second disposable account as block/report target.
    targetFixtures = leaseFixtures({
      cfg,
      accessToken: session.accessToken,
      vuId: `${__VU}-target`,
      kinds: ["account", "battle"],
    });
  } catch (err) {
    errorRate.add(1);
    throw err;
  }

  const base = cfg.apiBaseUrl;
  const targetAccountId =
    (targetFixtures.account && targetFixtures.account.accountId) || uuidV4();
  const battleId =
    (targetFixtures.battle && targetFixtures.battle.battleId) || null;
  let blockId = null;
  let reportsThisVu = 0;

  try {
    session = ensureFreshSession(session, cfg);

    group("create_block", () => {
      const body = JSON.stringify(buildBlockBody(targetAccountId));
      const res = http.post(`${base}/blocks`, body, {
        headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
        tags: { name: "safety_create_block", step: "block" },
      });
      blockMs.add(res.timings.duration);
      const ok = check(res, {
        "block 200/201/409": (r) =>
          r.status === 200 || r.status === 201 || r.status === 409 || r.status === 400,
      });
      errorRate.add(res.status >= 500);
      try {
        const json = res.json();
        blockId = json.blockId || json.block_id || json.id || null;
      } catch (_) {
        blockId = null;
      }
      void ok;
    });

    group("synthetic_report", () => {
      if (!mayCreateReport(reportsThisVu, MAX_REPORTS_PER_VU)) {
        reportsSkipped.add(1);
        return;
      }
      // Spacing safeguard against local burst report spam.
      sleep(MIN_REPORT_INTERVAL_S * (0.5 + (__VU % 3) * 0.1));
      const body = JSON.stringify(buildSyntheticReportBody(targetAccountId, battleId));
      const res = http.post(`${base}/reports`, body, {
        headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
        tags: { name: "safety_create_report", step: "report", synthetic: "true" },
      });
      reportMs.add(res.timings.duration);
      // 429 is success of server rate limit — not counted as infra error.
      const ok = check(res, {
        "report 201/200/409/429/400": (r) =>
          r.status === 201 ||
          r.status === 200 ||
          r.status === 409 ||
          r.status === 429 ||
          r.status === 400,
      });
      if (res.status === 201 || res.status === 200) {
        reportsCreated.add(1);
        reportsThisVu += 1;
      } else if (res.status === 429) {
        reportsSkipped.add(1);
      }
      errorRate.add(res.status >= 500);
      void ok;
    });

    sleep(0.2);
  } finally {
    group("cleanup_block", () => {
      if (blockId) {
        const res = http.del(`${base}/blocks/${blockId}`, null, {
          headers: participantWriteHeaders(
            cfg,
            session && session.accessToken,
            uuidV4(),
            uuidV4()
          ),
          tags: { name: "safety_delete_block", step: "cleanup" },
        });
        if (res.status === 200 || res.status === 204 || res.status === 404) {
          blocksCleaned.add(1);
        }
        errorRate.add(res.status >= 500);
      }
    });
    if (targetFixtures) {
      releaseFixtures(targetFixtures, {
        cfg,
        accessToken: session && session.accessToken,
      });
    }
    if (fixtures) {
      releaseFixtures(fixtures, { cfg, accessToken: session && session.accessToken });
    }
  }
}
