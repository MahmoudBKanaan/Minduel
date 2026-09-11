/**
 * k6 scenario: administration / content operations (ticket 2235).
 *
 * Journey share: 2% of integrated load (KB §30.4).
 * Uses synthetic privileged identities to exercise:
 *   - catalogue reads (admin content views)
 *   - draft edits (synthetic drafts only)
 *   - audit reads
 * MUST NOT mutate production-approved / ACTIVE catalogue content (D-023).
 *
 * Env:
 *   MINDUEL_ADMIN_API_BASE_URL  — admin API origin (defaults from API base + /admin)
 *   MINDUEL_TEST_ADMIN_TOKEN or MINDUEL_TEST_IDENTITY_TOKEN with admin scope
 *
 * Run:
 *   k6 run tests/performance/k6/scenarios/admin-content.js
 */

import http from "k6/http";
import { check, group, sleep } from "k6";
import { Rate, Trend, Counter } from "k6/metrics";
import {
  loadConfig,
  restReadHttpThresholds,
  uuidV4,
  envOptional,
  participantWriteHeaders,
  assertLoadTargetAllowed,
} from "../lib/config.js";
import { acquireSyntheticSession } from "../lib/auth.js";

const errorRate = new Rate("admin_content_errors");
const readMs = new Trend("admin_content_read_ms", true);
const draftMs = new Trend("admin_content_draft_ms", true);
const auditMs = new Trend("admin_content_audit_ms", true);
const blockedMutations = new Counter("admin_content_blocked_production_mutations");

const cfg = loadConfig();

/**
 * Resolve admin API base (separate origin preferred per KB §25 / §27).
 */
export function resolveAdminBase(config) {
  const explicit = envOptional("MINDUEL_ADMIN_API_BASE_URL");
  if (explicit) {
    return explicit.replace(/\/$/, "");
  }
  const api = (config.apiBaseUrl || "").replace(/\/$/, "");
  // Convention: participant /v1 → admin /v1/admin
  if (api.endsWith("/v1")) {
    return `${api}/admin`;
  }
  return `${api}/v1/admin`;
}

/**
 * Guard: refuse bodies that attempt to activate or approve production content.
 * @param {object} body
 * @returns {{ allowed: boolean, reason?: string }}
 */
export function assertDraftOnlyMutation(body) {
  if (!body || typeof body !== "object") {
    return { allowed: false, reason: "empty_body" };
  }
  const status = String(body.status || body.lifecycle || body.state || "").toUpperCase();
  const forbidden = new Set([
    "ACTIVE",
    "APPROVED",
    "PUBLISHED",
    "PRODUCTION",
    "LIVE",
  ]);
  if (forbidden.has(status)) {
    return {
      allowed: false,
      reason: `refusing status=${status}; only DRAFT/synthetic content may be mutated under load`,
    };
  }
  if (body.activate === true || body.publish === true || body.approve === true) {
    return { allowed: false, reason: "activate/publish/approve flags forbidden in load tests" };
  }
  if (body.productionApproved === true || body.production_approved === true) {
    return { allowed: false, reason: "productionApproved mutation forbidden" };
  }
  return { allowed: true };
}

/**
 * Synthetic draft payload — always lifecycle DRAFT and synthetic marker.
 * @param {string} language
 * @param {number} vu
 * @param {number} iter
 */
export function buildSyntheticDraftEdit(language, vu, iter) {
  return {
    lifecycle: "DRAFT",
    status: "DRAFT",
    synthetic: true,
    source: "k6.admin-content",
    language: language || "en",
    title: `PERF DRAFT vu${vu} it${iter}`,
    internalNotes: "Synthetic performance draft — not for production approval.",
    productionApproved: false,
    activate: false,
    publish: false,
    approve: false,
  };
}

/**
 * Acquire privileged synthetic admin session via test identity adapter.
 * Falls back to participant session only when MINDUEL_PERF_ADMIN_FALLBACK=true (dev).
 */
export function acquireAdminSession(config) {
  const adminToken =
    envOptional("MINDUEL_TEST_ADMIN_TOKEN") || config.testIdentityToken || "";
  const adminBase = resolveAdminBase(config);
  const identityBase =
    envOptional("MINDUEL_TEST_ADMIN_IDENTITY_URL") ||
    `${config.testIdentityUrl}/admin/sessions`;

  if (adminToken || config.testClientId) {
    const headers = {
      Accept: "application/json",
      "Content-Type": "application/json",
      "X-Correlation-Id": uuidV4(),
      "X-Minduel-Test-Adapter": "admin-identity-v1",
      "X-Minduel-Protocol-Version": config.protocolVersion || "1",
    };
    if (adminToken) {
      headers.Authorization = `Bearer ${adminToken}`;
    }
    const body = JSON.stringify({
      grant_type: adminToken ? "test_admin_token" : "client_credentials",
      client_id: config.testClientId || undefined,
      client_secret: config.testClientSecret || undefined,
      purpose: "performance_load",
      roles: ["CONTENT_EDITOR", "AUDIT_READER"],
      // Explicitly exclude production content approver / release roles for load.
      excludedRoles: ["CONTENT_APPROVER", "RELEASE_MANAGER", "SUPERADMIN"],
      synthetic: true,
    });
    const res = http.post(identityBase, body, {
      headers,
      tags: { name: "admin_identity_acquire", journey: "administration" },
    });
    if (res.status === 200 || res.status === 201) {
      let json = {};
      try {
        json = res.json();
      } catch (_) {
        json = {};
      }
      const accessToken = json.access_token || json.accessToken || adminToken;
      return {
        accessToken: String(accessToken || ""),
        adminBase,
        roles: json.roles || ["CONTENT_EDITOR", "AUDIT_READER"],
        synthetic: true,
      };
    }
  }

  if (String(envOptional("MINDUEL_PERF_ADMIN_FALLBACK") || "").toLowerCase() === "true") {
    const session = acquireSyntheticSession(config);
    return {
      accessToken: session.accessToken,
      adminBase,
      roles: ["CONTENT_EDITOR"],
      synthetic: true,
      fallback: true,
    };
  }

  throw new Error(
    "Admin synthetic identity unavailable. Set MINDUEL_TEST_ADMIN_TOKEN or admin identity adapter."
  );
}

function adminHeaders(session, config, idempotencyKey) {
  return participantWriteHeaders(
    {
      protocolVersion: config.protocolVersion,
      protocolHeader: config.protocolHeader,
      correlationHeader: config.correlationHeader,
      idempotencyHeader: config.idempotencyHeader,
    },
    session.accessToken,
    uuidV4(),
    idempotencyKey
  );
}

export const options = {
  scenarios: {
    admin_content: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "1m", target: 2 },
        { duration: "4m", target: 4 },
        { duration: "1m", target: 0 },
      ],
      gracefulRampDown: "20s",
      tags: { journey: "administration", share: "0.02" },
    },
  },
  thresholds: {
    ...restReadHttpThresholds(cfg),
    admin_content_errors: ["rate<0.05"],
    admin_content_read_ms: [
      `p(95)<${cfg.restRead.p95_ms}`,
      `p(99)<${cfg.restRead.p99_ms}`,
    ],
    admin_content_draft_ms: [
      `p(95)<${cfg.restWrite.p95_ms}`,
      `p(99)<${cfg.restWrite.p99_ms}`,
    ],
  },
  tags: {
    suite: "performance",
    scenario: "admin-content",
    ticket: "2235",
    kb: "30.4,13,25",
  },
};

export default function adminContentScenario() {
  // Re-validate production guard for admin origin as well.
  assertLoadTargetAllowed({
    envName: cfg.envName,
    apiBaseUrl: resolveAdminBase(cfg),
    allowProduction: envOptional("ALLOW_PRODUCTION_LOAD_TEST"),
  });

  let session;
  try {
    session = acquireAdminSession(cfg);
  } catch (err) {
    errorRate.add(1);
    throw err;
  }

  const base = session.adminBase;
  const language = cfg.language;

  group("admin_catalogue_reads", () => {
    const paths = [
      `/content/competitions?language=${language}&lifecycle=DRAFT&limit=20`,
      `/content/competitions?language=${language}&lifecycle=ACTIVE&limit=20&mode=read_only`,
      `/content/questions?language=${language}&lifecycle=DRAFT&limit=20`,
      `/content/assessment-packs?language=${language}&limit=10`,
    ];
    for (const path of paths) {
      const res = http.get(`${base}${path}`, {
        headers: adminHeaders(session, cfg),
        tags: { name: "admin_catalogue_read", step: "read" },
      });
      readMs.add(res.timings.duration);
      check(res, {
        "catalogue read 200/403/404": (r) =>
          r.status === 200 || r.status === 403 || r.status === 404,
      });
      errorRate.add(res.status >= 500);
    }
  });

  group("admin_draft_edits_synthetic_only", () => {
    const draftBody = buildSyntheticDraftEdit(language, __VU, __ITER);
    const guard = assertDraftOnlyMutation(draftBody);
    if (!guard.allowed) {
      blockedMutations.add(1);
      errorRate.add(1);
      return;
    }

    // Create or patch synthetic draft only — never ACTIVE production rows.
    const create = http.post(
      `${base}/content/competitions/drafts`,
      JSON.stringify(draftBody),
      {
        headers: adminHeaders(session, cfg, uuidV4()),
        tags: { name: "admin_draft_create", step: "draft", synthetic: "true" },
      }
    );
    draftMs.add(create.timings.duration);
    check(create, {
      "draft create 200/201/400/403/404": (r) =>
        r.status === 200 ||
        r.status === 201 ||
        r.status === 400 ||
        r.status === 403 ||
        r.status === 404,
    });
    errorRate.add(create.status >= 500);

    let draftId = `perf-draft-${__VU}-${__ITER}`;
    try {
      const json = create.json();
      draftId = json.id || json.draftId || json.draft_id || draftId;
    } catch (_) {
      /* keep synthetic id */
    }

    // Forbidden mutation probe: ensure client-side guard blocks production status.
    const forbidden = assertDraftOnlyMutation({ status: "ACTIVE", title: "x" });
    if (!forbidden.allowed) {
      blockedMutations.add(1);
    }

    const patchBody = Object.assign({}, draftBody, {
      title: `${draftBody.title} edited`,
      status: "DRAFT",
    });
    const patchGuard = assertDraftOnlyMutation(patchBody);
    if (!patchGuard.allowed) {
      blockedMutations.add(1);
      return;
    }
    const patch = http.patch(
      `${base}/content/competitions/drafts/${encodeURIComponent(draftId)}`,
      JSON.stringify(patchBody),
      {
        headers: adminHeaders(session, cfg, uuidV4()),
        tags: { name: "admin_draft_edit", step: "draft", synthetic: "true" },
      }
    );
    draftMs.add(patch.timings.duration);
    check(patch, {
      "draft edit 200/204/400/403/404": (r) =>
        r.status === 200 ||
        r.status === 204 ||
        r.status === 400 ||
        r.status === 403 ||
        r.status === 404,
    });
    errorRate.add(patch.status >= 500);
  });

  group("admin_audit_reads", () => {
    const res = http.get(
      `${base}/audit/events?limit=50&source=content&syntheticOnly=true`,
      {
        headers: adminHeaders(session, cfg),
        tags: { name: "admin_audit_read", step: "audit" },
      }
    );
    auditMs.add(res.timings.duration);
    check(res, {
      "audit read 200/403/404": (r) =>
        r.status === 200 || r.status === 403 || r.status === 404,
    });
    errorRate.add(res.status >= 500);

    const detail = http.get(`${base}/audit/events/latest`, {
      headers: adminHeaders(session, cfg),
      tags: { name: "admin_audit_detail", step: "audit" },
    });
    auditMs.add(detail.timings.duration);
    check(detail, {
      "audit detail 200/403/404": (r) =>
        r.status === 200 || r.status === 403 || r.status === 404,
    });
  });

  sleep(0.3 + Math.random() * 0.4);
}
