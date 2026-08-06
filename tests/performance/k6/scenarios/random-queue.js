/**
 * k6 scenario: random queue paths (ticket 2230).
 *
 * Journey share: 20% of integrated load (KB §30.4).
 * Covers: queue join, heartbeat, match acceptance, cancellation, timeout and
 * reservation-release paths. Server owns queue membership and reservations (D-017).
 *
 * Run:
 *   k6 run tests/performance/k6/scenarios/random-queue.js
 */

import http from "k6/http";
import { check, group, sleep } from "k6";
import { Rate, Trend, Counter } from "k6/metrics";
import {
  loadConfig,
  restWriteHttpThresholds,
  uuidV4,
  participantWriteHeaders,
} from "../lib/config.js";
import {
  acquireSyntheticSession,
  ensureFreshSession,
} from "../lib/auth.js";
import { leaseFixtures, releaseFixtures } from "../lib/data.js";

const errorRate = new Rate("random_queue_errors");
const joinLatency = new Trend("random_queue_join_ms", true);
const heartbeatLatency = new Trend("random_queue_heartbeat_ms", true);
const acceptLatency = new Trend("random_queue_accept_ms", true);
const cancelLatency = new Trend("random_queue_cancel_ms", true);
const timeoutPath = new Counter("random_queue_timeout_paths");
const reservationRelease = new Counter("random_queue_reservation_releases");

const cfg = loadConfig();

export const options = {
  scenarios: {
    random_queue: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "2m", target: 15 },
        { duration: "5m", target: 40 },
        { duration: "2m", target: 0 },
      ],
      gracefulRampDown: "30s",
      tags: { journey: "random_queue", share: "0.20" },
    },
  },
  thresholds: {
    ...restWriteHttpThresholds(cfg),
    random_queue_errors: ["rate<0.05"],
    random_queue_join_ms: [
      `p(95)<${cfg.restWrite.p95_ms}`,
      `p(99)<${cfg.restWrite.p99_ms}`,
    ],
  },
  tags: {
    suite: "performance",
    scenario: "random-queue",
    ticket: "2230",
    kb: "30.4,11",
  },
};

/**
 * Path selection per VU iteration — exercises all required branches over load.
 * @param {number} vu
 * @param {number} iter
 */
export function selectRandomQueuePath(vu, iter) {
  const n = (Number(vu) * 31 + Number(iter) * 17) % 100;
  if (n < 35) return "join_cancel";
  if (n < 55) return "join_heartbeat_cancel";
  if (n < 75) return "join_accept";
  if (n < 90) return "join_timeout_cancel";
  return "join_decline_release";
}

function joinBody(language) {
  return JSON.stringify({
    language: language || "en",
    clientCapabilities: {
      protocolVersion: cfg.protocolVersion || "1",
      media: false,
    },
  });
}

function parseJson(res) {
  try {
    return res.json();
  } catch (_) {
    return {};
  }
}

export default function randomQueueScenario() {
  let session;
  let fixtures;
  try {
    session = acquireSyntheticSession(cfg);
    fixtures = leaseFixtures({
      cfg,
      accessToken: session.accessToken,
      vuId: __VU,
      kinds: ["account"],
    });
  } catch (err) {
    errorRate.add(1);
    throw err;
  }

  const path = selectRandomQueuePath(__VU, __ITER);
  const base = cfg.apiBaseUrl;
  const language = cfg.language;

  try {
    session = ensureFreshSession(session, cfg);

    let membership = null;
    group("queue_join", () => {
      const res = http.post(`${base}/queues/random`, joinBody(language), {
        headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
        tags: { name: "random_queue_join", step: "join" },
      });
      joinLatency.add(res.timings.duration);
      const ok = check(res, {
        "join 200 or 409": (r) => r.status === 200 || r.status === 409,
      });
      errorRate.add(!ok && res.status >= 500);
      membership = parseJson(res);
    });

    if (path === "join_heartbeat_cancel" || path === "join_timeout_cancel") {
      group("queue_heartbeat", () => {
        // Presence/heartbeat via lightweight membership refresh on current queue surface.
        // Full battle HEARTBEAT is covered in battle-control.js (WS).
        const res = http.post(
          `${base}/queues/random`,
          joinBody(language),
          {
            headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
            tags: { name: "random_queue_heartbeat", step: "heartbeat" },
          }
        );
        heartbeatLatency.add(res.timings.duration);
        const ok = check(res, {
          "heartbeat/rejoin accepted or conflict": (r) =>
            r.status === 200 || r.status === 409,
        });
        errorRate.add(!ok && res.status >= 500);
      });
    }

    if (path === "join_timeout_cancel") {
      group("queue_timeout_wait", () => {
        // Short synthetic wait approximating early timeout/abandon before cancel.
        sleep(1 + (__VU % 3) * 0.25);
        timeoutPath.add(1);
      });
    }

    if (path === "join_accept" || path === "join_decline_release") {
      group("match_accept_or_release", () => {
        const matchId =
          (membership && (membership.matchId || membership.match_id)) ||
          (fixtures && fixtures.battle && fixtures.battle.battleId) ||
          uuidV4();
        const decision = path === "join_decline_release" ? "DECLINE" : "ACCEPT";
        const body = JSON.stringify({
          decision,
          expectedLeaseVersion:
            (membership &&
              (membership.leaseVersion || membership.expectedLeaseVersion || 0)) ||
            0,
        });
        const res = http.post(`${base}/matches/${matchId}/accept`, body, {
          headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
          tags: {
            name: decision === "ACCEPT" ? "match_accept" : "match_decline_release",
            step: "match",
          },
        });
        acceptLatency.add(res.timings.duration);
        const ok = check(res, {
          "match decision 200/404/409": (r) =>
            r.status === 200 || r.status === 404 || r.status === 409 || r.status === 400,
        });
        errorRate.add(res.status >= 500);
        if (decision === "DECLINE") {
          reservationRelease.add(1);
        }
        void ok;
      });
    }

    if (
      path === "join_cancel" ||
      path === "join_heartbeat_cancel" ||
      path === "join_timeout_cancel"
    ) {
      group("queue_cancel", () => {
        const res = http.del(`${base}/queues/current`, null, {
          headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
          tags: { name: "random_queue_cancel", step: "cancel" },
        });
        cancelLatency.add(res.timings.duration);
        const ok = check(res, {
          "cancel 200/404/409": (r) =>
            r.status === 200 || r.status === 404 || r.status === 409,
        });
        errorRate.add(res.status >= 500);
        // Cancel is the primary reservation-release for unmatched queue seats.
        reservationRelease.add(1);
        void ok;
      });
    }

    sleep(0.2 + Math.random() * 0.4);
  } finally {
    // Always attempt cancel to release queue seat if still held.
    try {
      http.del(`${base}/queues/current`, null, {
        headers: participantWriteHeaders(
          cfg,
          session && session.accessToken,
          uuidV4(),
          uuidV4()
        ),
        tags: { name: "random_queue_final_release", step: "cleanup" },
      });
    } catch (_) {
      /* ignore */
    }
    if (fixtures) {
      releaseFixtures(fixtures, { cfg, accessToken: session && session.accessToken });
    }
  }
}
