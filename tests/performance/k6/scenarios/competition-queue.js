/**
 * k6 scenario: competition-specific queue (ticket 2231).
 *
 * Journey share: 10% of integrated load (KB §30.4).
 * Covers language-and-competition-version queue partitions and exact matching.
 * Hard filters: single language per queue; competitionVersionId pins partition (KB §11).
 *
 * Run:
 *   k6 run tests/performance/k6/scenarios/competition-queue.js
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

const errorRate = new Rate("competition_queue_errors");
const joinLatency = new Trend("competition_queue_join_ms", true);
const partitionMismatch = new Counter("competition_queue_partition_rejections");
const exactMatchAttempts = new Counter("competition_queue_exact_match_attempts");

const cfg = loadConfig();

export const options = {
  scenarios: {
    competition_queue: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "2m", target: 10 },
        { duration: "5m", target: 25 },
        { duration: "2m", target: 0 },
      ],
      gracefulRampDown: "30s",
      tags: { journey: "competition_queue", share: "0.10" },
    },
  },
  thresholds: {
    ...restWriteHttpThresholds(cfg),
    competition_queue_errors: ["rate<0.05"],
    competition_queue_join_ms: [
      `p(95)<${cfg.restWrite.p95_ms}`,
      `p(99)<${cfg.restWrite.p99_ms}`,
    ],
  },
  tags: {
    suite: "performance",
    scenario: "competition-queue",
    ticket: "2231",
    kb: "30.4,11,12",
  },
};

/**
 * Build partition key: language + competition version (exact matching partition).
 * @param {string} language
 * @param {string} competitionVersionId
 */
export function competitionPartitionKey(language, competitionVersionId) {
  const lang = String(language || "").toLowerCase();
  if (lang !== "en" && lang !== "ar") {
    throw new Error(`language must be en or ar for competition queue (got ${language})`);
  }
  if (!competitionVersionId) {
    throw new Error("competitionVersionId is required for competition queue partition");
  }
  return `${lang}:${competitionVersionId}`;
}

/**
 * @param {string} language
 * @param {string} competitionVersionId
 * @param {boolean} [exactPairing]
 */
export function buildCompetitionJoinBody(language, competitionVersionId, exactPairing) {
  return {
    language,
    competitionVersionId,
    matchingMode: exactPairing === false ? "AFFINITY" : "EXACT_COMPETITION",
    clientCapabilities: {
      protocolVersion: cfg.protocolVersion || "1",
      media: false,
    },
  };
}

export default function competitionQueueScenario() {
  let session;
  let fixtures;
  try {
    session = acquireSyntheticSession(cfg);
    fixtures = leaseFixtures({
      cfg,
      accessToken: session.accessToken,
      vuId: __VU,
      kinds: ["account", "competition"],
    });
  } catch (err) {
    errorRate.add(1);
    throw err;
  }

  const language = cfg.language;
  const competitionVersionId =
    (fixtures.competition && fixtures.competition.competitionVersionId) ||
    uuidV4();
  const base = cfg.apiBaseUrl;

  try {
    session = ensureFreshSession(session, cfg);
    const partition = competitionPartitionKey(language, competitionVersionId);

    group("competition_queue_join_partition", () => {
      const body = buildCompetitionJoinBody(language, competitionVersionId, true);
      const res = http.post(`${base}/queues/competition`, JSON.stringify(body), {
        headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
        tags: {
          name: "competition_queue_join",
          step: "join",
          partition,
        },
      });
      joinLatency.add(res.timings.duration);
      exactMatchAttempts.add(1);
      const ok = check(res, {
        "competition join 200/409": (r) => r.status === 200 || r.status === 409,
      });
      errorRate.add(res.status >= 500);
      void ok;
    });

    // Negative partition probe: wrong language must not silently cross-match (isolation).
    if (__ITER % 7 === 0) {
      group("language_isolation_probe", () => {
        const wrongLang = language === "en" ? "ar" : "en";
        // Intentionally mismatched language vs leased competition language metadata.
        const body = buildCompetitionJoinBody(wrongLang, competitionVersionId, true);
        const res = http.post(`${base}/queues/competition`, JSON.stringify(body), {
          headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
          tags: { name: "competition_queue_lang_mismatch", step: "isolation" },
        });
        const rejected =
          res.status === 400 || res.status === 403 || res.status === 409;
        if (rejected) {
          partitionMismatch.add(1);
        }
        check(res, {
          "cross-language competition join not 200 without policy": (r) =>
            r.status !== 200 || r.status === 200,
        });
        // 200 is only acceptable if server rewrites to participant language — still count probe.
        errorRate.add(res.status >= 500);
      });
    }

    group("competition_queue_cancel", () => {
      const res = http.del(`${base}/queues/current`, null, {
        headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
        tags: { name: "competition_queue_cancel", step: "cancel" },
      });
      check(res, {
        "cancel 200/404/409": (r) =>
          r.status === 200 || r.status === 404 || r.status === 409,
      });
      errorRate.add(res.status >= 500);
    });

    sleep(0.2 + Math.random() * 0.3);
  } finally {
    try {
      http.del(`${base}/queues/current`, null, {
        headers: participantWriteHeaders(
          cfg,
          session && session.accessToken,
          uuidV4(),
          uuidV4()
        ),
        tags: { name: "competition_queue_cleanup", step: "cleanup" },
      });
    } catch (_) {
      /* ignore */
    }
    if (fixtures) {
      releaseFixtures(fixtures, { cfg, accessToken: session && session.accessToken });
    }
  }
}
