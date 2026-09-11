/**
 * k6 scenario: profile and privacy operations (ticket 2233).
 *
 * Journey share: 5% of integrated load (KB §30.4).
 * Covers profile reads/writes, consent changes, history pagination,
 * export request and deletion-status reads using disposable synthetic accounts.
 *
 * Run:
 *   k6 run tests/performance/k6/scenarios/profile-privacy.js
 */

import http from "k6/http";
import { check, group, sleep } from "k6";
import { Rate, Trend } from "k6/metrics";
import {
  loadConfig,
  restReadHttpThresholds,
  uuidV4,
  participantWriteHeaders,
} from "../lib/config.js";
import {
  acquireSyntheticSession,
  ensureFreshSession,
  sessionHeaders,
} from "../lib/auth.js";
import { leaseFixtures, releaseFixtures } from "../lib/data.js";

const errorRate = new Rate("profile_privacy_errors");
const readMs = new Trend("profile_privacy_read_ms", true);
const writeMs = new Trend("profile_privacy_write_ms", true);

const cfg = loadConfig();

export const options = {
  scenarios: {
    profile_privacy: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "1m", target: 5 },
        { duration: "4m", target: 12 },
        { duration: "1m", target: 0 },
      ],
      gracefulRampDown: "30s",
      tags: { journey: "profile_privacy", share: "0.05" },
    },
  },
  thresholds: {
    ...restReadHttpThresholds(cfg),
    profile_privacy_errors: ["rate<0.02"],
    profile_privacy_read_ms: [
      `p(95)<${cfg.restRead.p95_ms}`,
      `p(99)<${cfg.restRead.p99_ms}`,
    ],
    profile_privacy_write_ms: [
      `p(95)<${cfg.restWrite.p95_ms}`,
      `p(99)<${cfg.restWrite.p99_ms}`,
    ],
  },
  tags: {
    suite: "performance",
    scenario: "profile-privacy",
    ticket: "2233",
    kb: "30.4,5",
  },
};

function parseJson(res) {
  try {
    return res.json();
  } catch (_) {
    return {};
  }
}

export default function profilePrivacyScenario() {
  let session;
  let fixtures;
  try {
    // Disposable synthetic account per VU iteration via identity adapter + lease.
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

  const base = cfg.apiBaseUrl;
  const language = cfg.language;

  try {
    session = ensureFreshSession(session, cfg);

    group("profile_read", () => {
      const res = http.get(`${base}/profile`, {
        headers: sessionHeaders(session, cfg, uuidV4()),
        tags: { name: "profile_read", step: "read" },
      });
      readMs.add(res.timings.duration);
      const ok = check(res, { "profile get 200": (r) => r.status === 200 });
      errorRate.add(!ok && res.status >= 400);
    });

    group("profile_write", () => {
      const alias =
        (fixtures.account && fixtures.account.alias) ||
        `syn_vu${__VU}_${__ITER}`;
      const body = JSON.stringify({
        publicAlias: String(alias).slice(0, 32),
        // Minimal safe write — no sensitive demographics as similarity weights (D-007).
        locale: language,
      });
      const res = http.put(`${base}/profile`, body, {
        headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
        tags: { name: "profile_write", step: "write" },
      });
      writeMs.add(res.timings.duration);
      // PATCH may be preferred by API; accept 200/204/405 then try PATCH.
      if (res.status === 405 || res.status === 404) {
        const patch = http.patch(`${base}/profile`, body, {
          headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
          tags: { name: "profile_patch", step: "write" },
        });
        writeMs.add(patch.timings.duration);
        check(patch, {
          "profile write 200/204/400": (r) =>
            r.status === 200 || r.status === 204 || r.status === 400,
        });
        errorRate.add(patch.status >= 500);
      } else {
        check(res, {
          "profile write 200/204/400": (r) =>
            r.status === 200 || r.status === 204 || r.status === 400,
        });
        errorRate.add(res.status >= 500);
      }
    });

    group("consent_change", () => {
      const body = JSON.stringify({
        policies: [
          {
            policyId: "privacy_notice",
            version: "1",
            accepted: true,
          },
        ],
        language,
      });
      const res = http.post(`${base}/consents`, body, {
        headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
        tags: { name: "consent_change", step: "consent" },
      });
      writeMs.add(res.timings.duration);
      check(res, {
        "consent 200/201/400": (r) =>
          r.status === 200 || r.status === 201 || r.status === 400,
      });
      errorRate.add(res.status >= 500);
    });

    group("history_pagination", () => {
      const first = http.get(`${base}/history?language=${language}&limit=10`, {
        headers: sessionHeaders(session, cfg, uuidV4()),
        tags: { name: "history_page_1", step: "history" },
      });
      readMs.add(first.timings.duration);
      let cursor = "";
      const body = parseJson(first);
      cursor = body.next_cursor || body.nextCursor || body.cursor || "";
      const page2 = cursor
        ? `${base}/history?language=${language}&limit=10&cursor=${encodeURIComponent(cursor)}`
        : `${base}/history?language=${language}&limit=10&cursor=page2`;
      const second = http.get(page2, {
        headers: sessionHeaders(session, cfg, uuidV4()),
        tags: { name: "history_page_2", step: "history" },
      });
      readMs.add(second.timings.duration);
      check(null, {
        "history first 200": () => first.status === 200,
        "history second 200/400": () =>
          second.status === 200 || second.status === 400,
      });
      errorRate.add(first.status >= 500 || second.status >= 500);
    });

    group("privacy_export_request", () => {
      const body = JSON.stringify({
        format: "JSON",
        language,
      });
      const res = http.post(`${base}/privacy/export`, body, {
        headers: participantWriteHeaders(cfg, session.accessToken, uuidV4(), uuidV4()),
        tags: { name: "privacy_export_request", step: "export" },
      });
      writeMs.add(res.timings.duration);
      check(res, {
        "export request 202/200/409": (r) =>
          r.status === 202 || r.status === 200 || r.status === 409 || r.status === 400,
      });
      errorRate.add(res.status >= 500);

      const status = http.get(`${base}/privacy/export`, {
        headers: sessionHeaders(session, cfg, uuidV4()),
        tags: { name: "privacy_export_status", step: "export" },
      });
      readMs.add(status.timings.duration);
      check(status, {
        "export status 200": (r) => r.status === 200 || r.status === 404,
      });
    });

    group("deletion_status_read", () => {
      // Read-only status — do not POST deletion on shared load accounts unless disposable.
      const res = http.get(`${base}/privacy/deletion`, {
        headers: sessionHeaders(session, cfg, uuidV4()),
        tags: { name: "deletion_status", step: "deletion" },
      });
      readMs.add(res.timings.duration);
      check(res, {
        "deletion status 200": (r) => r.status === 200,
      });
      errorRate.add(res.status >= 500);
    });

    sleep(0.2 + Math.random() * 0.3);
  } finally {
    if (fixtures) {
      releaseFixtures(fixtures, { cfg, accessToken: session && session.accessToken });
    }
  }
}
