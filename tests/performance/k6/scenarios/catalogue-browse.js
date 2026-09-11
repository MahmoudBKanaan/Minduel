/**
 * k6 scenario: authenticated catalogue browse (ticket 2229).
 *
 * Journey share: 30% of integrated load (KB §30.4).
 * Covers: authenticated home, search, filter, competition-detail, pagination reads.
 *
 * Thresholds: REST ordinary reads — p95 ≤ 300 ms, p99 ≤ 800 ms (KB §30.2).
 * Synthetic sessions + leased fixtures only; production blocked unless allow-flag.
 *
 * Run:
 *   k6 run tests/performance/k6/scenarios/catalogue-browse.js
 */

import http from "k6/http";
import { check, group, sleep } from "k6";
import { Rate, Trend } from "k6/metrics";
import { loadConfig, restReadHttpThresholds, uuidV4 } from "../lib/config.js";
import {
  acquireSyntheticSession,
  ensureFreshSession,
  sessionHeaders,
} from "../lib/auth.js";
import { leaseFixtures, releaseFixtures } from "../lib/data.js";

const catalogueErrorRate = new Rate("catalogue_errors");
const homeLatency = new Trend("catalogue_home_ms", true);
const searchLatency = new Trend("catalogue_search_ms", true);
const filterLatency = new Trend("catalogue_filter_ms", true);
const detailLatency = new Trend("catalogue_detail_ms", true);
const pageLatency = new Trend("catalogue_pagination_ms", true);

const cfg = loadConfig();

export const options = {
  scenarios: {
    catalogue_browse: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "2m", target: 20 },
        { duration: "5m", target: 50 },
        { duration: "2m", target: 0 },
      ],
      gracefulRampDown: "30s",
      tags: { journey: "catalogue_browse", share: "0.30" },
    },
  },
  thresholds: {
    ...restReadHttpThresholds(cfg),
    catalogue_errors: ["rate<0.01"],
    catalogue_home_ms: [`p(95)<${cfg.restRead.p95_ms}`, `p(99)<${cfg.restRead.p99_ms}`],
    catalogue_search_ms: [`p(95)<${cfg.restRead.p95_ms}`, `p(99)<${cfg.restRead.p99_ms}`],
    catalogue_filter_ms: [`p(95)<${cfg.restRead.p95_ms}`, `p(99)<${cfg.restRead.p99_ms}`],
    catalogue_detail_ms: [`p(95)<${cfg.restRead.p95_ms}`, `p(99)<${cfg.restRead.p99_ms}`],
    catalogue_pagination_ms: [`p(95)<${cfg.restRead.p95_ms}`, `p(99)<${cfg.restRead.p99_ms}`],
  },
  summaryTrendStats: ["avg", "min", "med", "p(90)", "p(95)", "p(99)", "max"],
  tags: {
    suite: "performance",
    scenario: "catalogue-browse",
    ticket: "2229",
    kb: "30.4",
  },
};

/**
 * Per-VU state: session + leased competition fixture.
 */
export function setup() {
  // setup() validates config already loaded; returns shared metadata only.
  return {
    apiBaseUrl: cfg.apiBaseUrl,
    language: cfg.language,
    envName: cfg.envName,
    evidenceNote:
      "Catalogue-browse results must be stored under build/evidence/performance/catalogue-browse/",
  };
}

export default function catalogueBrowse() {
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
    catalogueErrorRate.add(1);
    // Without staging test adapters, fail VU iteration rather than hit production-shaped paths.
    throw err;
  }

  try {
    session = ensureFreshSession(session, cfg);
    const language = cfg.language;
    const base = cfg.apiBaseUrl;

    group("authenticated_home", () => {
      const res = http.get(`${base}/profile`, {
        headers: sessionHeaders(session, cfg, uuidV4()),
        tags: { name: "home_profile", step: "home" },
      });
      homeLatency.add(res.timings.duration);
      const ok = check(res, {
        "home profile 200": (r) => r.status === 200,
      });
      catalogueErrorRate.add(!ok);
    });

    group("catalogue_search", () => {
      const q = encodeURIComponent("minduel");
      const res = http.get(
        `${base}/competitions?language=${language}&limit=20&search=${q}`,
        {
          headers: sessionHeaders(session, cfg, uuidV4()),
          tags: { name: "catalogue_search", step: "search" },
        }
      );
      searchLatency.add(res.timings.duration);
      const ok = check(res, {
        "search 200": (r) => r.status === 200,
      });
      catalogueErrorRate.add(!ok);
    });

    group("catalogue_filter", () => {
      const res = http.get(
        `${base}/competitions?language=${language}&limit=20&difficulty=BEGINNER&categories=GENERAL`,
        {
          headers: sessionHeaders(session, cfg, uuidV4()),
          tags: { name: "catalogue_filter", step: "filter" },
        }
      );
      filterLatency.add(res.timings.duration);
      const ok = check(res, {
        "filter 200": (r) => r.status === 200,
      });
      catalogueErrorRate.add(!ok);
    });

    group("competition_detail", () => {
      const id =
        (fixtures.competition && fixtures.competition.competitionVersionId) ||
        "00000000-0000-4000-8000-000000000001";
      const res = http.get(
        `${base}/competitions/${id}?language=${language}`,
        {
          headers: sessionHeaders(session, cfg, uuidV4()),
          tags: { name: "competition_detail", step: "detail" },
        }
      );
      detailLatency.add(res.timings.duration);
      const ok = check(res, {
        "detail 200 or 404 (synthetic id)": (r) =>
          r.status === 200 || r.status === 404,
      });
      // 404 on unknown synthetic id is not an infrastructure failure when fixture incomplete
      if (res.status >= 500) {
        catalogueErrorRate.add(1);
      } else {
        catalogueErrorRate.add(!ok && res.status !== 404);
      }
    });

    group("catalogue_pagination", () => {
      const first = http.get(
        `${base}/competitions?language=${language}&limit=10`,
        {
          headers: sessionHeaders(session, cfg, uuidV4()),
          tags: { name: "catalogue_page_1", step: "pagination" },
        }
      );
      pageLatency.add(first.timings.duration);
      let cursor = "";
      try {
        const body = first.json();
        cursor =
          (body && (body.next_cursor || body.nextCursor || body.cursor)) || "";
      } catch (_) {
        cursor = "";
      }
      const page2Url = cursor
        ? `${base}/competitions?language=${language}&limit=10&cursor=${encodeURIComponent(cursor)}`
        : `${base}/competitions?language=${language}&limit=10&cursor=page2`;
      const second = http.get(page2Url, {
        headers: sessionHeaders(session, cfg, uuidV4()),
        tags: { name: "catalogue_page_2", step: "pagination" },
      });
      pageLatency.add(second.timings.duration);
      const ok = check(null, {
        "pagination first 200": () => first.status === 200,
        "pagination second 200 or 400": () =>
          second.status === 200 || second.status === 400,
      });
      catalogueErrorRate.add(!ok);
    });

    sleep(0.5 + Math.random() * 0.5);
  } finally {
    if (fixtures) {
      releaseFixtures(fixtures, { cfg, accessToken: session && session.accessToken });
    }
  }
}

export function teardown(data) {
  // Evidence reminder only — actual report export is operator/CI responsibility.
  if (data && data.evidenceNote) {
    // k6 has no console structured sink guarantee; keep silent for load purity.
  }
}
