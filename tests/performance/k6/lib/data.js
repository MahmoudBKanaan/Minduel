/**
 * Synthetic fixture lease / release for performance runs (ticket 2228).
 * Leases unique account, competition and battle fixtures from the test-data service
 * and releases them after execution so parallel VUs never share mutable state.
 *
 * Env: MINDUEL_TEST_DATA_URL (or derived from API base). Auth via test identity token
 * or client credentials already present on the load generator — never hard-coded here.
 */

import http from "k6/http";
import { check } from "k6";
import { loadConfig, uuidV4, envOptional } from "./config.js";

/**
 * @typedef {object} LeasedFixtures
 * @property {string} leaseId
 * @property {object} account
 * @property {object} competition
 * @property {object} battle
 * @property {string} language
 * @property {number} leasedAtMs
 */

/**
 * @param {ReturnType<typeof loadConfig>} cfg
 * @param {string} [accessToken]
 */
function dataServiceHeaders(cfg, accessToken) {
  const headers = {
    Accept: "application/json",
    "Content-Type": "application/json",
    "X-Correlation-Id": uuidV4(),
    "X-Minduel-Test-Adapter": "data-v1",
    "X-Minduel-Protocol-Version": cfg.protocolVersion || "1",
  };
  const token = accessToken || cfg.testIdentityToken || "";
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  } else if (cfg.testClientId && cfg.testClientSecret) {
    // Basic client auth for data plane when identity token is not yet issued.
    // Values originate only from environment injection.
    const raw = `${cfg.testClientId}:${cfg.testClientSecret}`;
    headers.Authorization = `Basic ${bytesToBase64(raw)}`;
  }
  return headers;
}

/**
 * Minimal base64 for k6 / JS without Buffer (ASCII secrets only).
 * @param {string} str
 */
export function bytesToBase64(str) {
  const chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
  let output = "";
  let i = 0;
  const bytes = [];
  for (let c = 0; c < str.length; c += 1) {
    bytes.push(str.charCodeAt(c) & 0xff);
  }
  while (i < bytes.length) {
    const a = bytes[i++];
    const b = i < bytes.length ? bytes[i++] : NaN;
    const c = i < bytes.length ? bytes[i++] : NaN;
    const bitmap = (a << 16) | ((b || 0) << 8) | (c || 0);
    output += chars.charAt((bitmap >> 18) & 63);
    output += chars.charAt((bitmap >> 12) & 63);
    output += Number.isNaN(b) ? "=" : chars.charAt((bitmap >> 6) & 63);
    output += Number.isNaN(c) ? "=" : chars.charAt(bitmap & 63);
  }
  return output;
}

/**
 * Build lease request body for the test-data service.
 * @param {{ language: string, kinds?: string[], vuId?: string|number }} opts
 */
export function buildLeaseRequest(opts) {
  const kinds = opts.kinds || ["account", "competition", "battle"];
  return {
    purpose: "performance_load",
    language: opts.language || "en",
    exclusive: true,
    kinds,
    metadata: {
      generator: "k6",
      vu: opts.vuId != null ? String(opts.vuId) : "0",
      ticket: "2228",
    },
  };
}

/**
 * Normalise lease response into a stable fixture bag.
 * @param {object} json
 * @param {string} language
 * @returns {LeasedFixtures}
 */
export function parseLeaseResponse(json, language) {
  if (!json || typeof json !== "object") {
    throw new Error("Test-data service returned empty lease body");
  }
  const leaseId = json.lease_id || json.leaseId || json.id;
  if (!leaseId) {
    throw new Error("Test-data service response missing lease_id");
  }
  const fixtures = json.fixtures || json;
  const account = fixtures.account || json.account || {};
  const competition = fixtures.competition || json.competition || {};
  const battle = fixtures.battle || json.battle || {};

  return {
    leaseId: String(leaseId),
    account: {
      accountId: account.account_id || account.accountId || account.id || "",
      alias: account.alias || account.public_alias || "",
      language: account.language || language,
    },
    competition: {
      competitionVersionId:
        competition.competition_version_id ||
        competition.competitionVersionId ||
        competition.id ||
        "",
      slug: competition.slug || "",
      language: competition.language || language,
    },
    battle: {
      battleId: battle.battle_id || battle.battleId || battle.id || "",
      language: battle.language || language,
    },
    language: language || "en",
    leasedAtMs: Date.now(),
  };
}

/**
 * Lease unique synthetic account, competition and battle fixtures.
 * @param {object} [options]
 * @param {ReturnType<typeof loadConfig>} [options.cfg]
 * @param {string} [options.accessToken]
 * @param {string|number} [options.vuId]
 * @param {string[]} [options.kinds]
 * @returns {LeasedFixtures}
 */
export function leaseFixtures(options) {
  const opts = options || {};
  const config = opts.cfg || loadConfig();
  const body = buildLeaseRequest({
    language: config.language,
    kinds: opts.kinds,
    vuId: opts.vuId,
  });
  const url = `${config.testDataUrl}/leases`;
  const res = http.post(url, JSON.stringify(body), {
    headers: dataServiceHeaders(config, opts.accessToken),
    tags: { name: "test_data_lease", journey: "data" },
  });

  const ok = check(res, {
    "test-data lease status 200/201": (r) => r.status === 200 || r.status === 201,
  });
  if (!ok) {
    throw new Error(`Test-data lease failed: HTTP ${res.status}`);
  }

  let json;
  try {
    json = res.json();
  } catch (_) {
    throw new Error("Test-data lease returned non-JSON body");
  }
  return parseLeaseResponse(json, config.language);
}

/**
 * Release leased fixtures after VU execution (best-effort idempotent).
 * @param {LeasedFixtures|string} lease
 * @param {object} [options]
 * @param {ReturnType<typeof loadConfig>} [options.cfg]
 * @param {string} [options.accessToken]
 * @returns {boolean} true when release acknowledged
 */
export function releaseFixtures(lease, options) {
  const opts = options || {};
  const config = opts.cfg || loadConfig();
  const leaseId = typeof lease === "string" ? lease : lease && lease.leaseId;
  if (!leaseId) {
    return false;
  }
  const url = `${config.testDataUrl}/leases/${encodeURIComponent(leaseId)}`;
  const res = http.del(
    url,
    null,
    {
      headers: dataServiceHeaders(config, opts.accessToken),
      tags: { name: "test_data_release", journey: "data" },
    }
  );
  const ok = check(res, {
    "test-data release status 200/204": (r) =>
      r.status === 200 || r.status === 204 || r.status === 404,
  });
  return ok;
}

/**
 * Run a function with automatic lease + release (k6 setup/teardown helper pattern).
 * @template T
 * @param {(fixtures: LeasedFixtures) => T} fn
 * @param {object} [options]
 * @returns {T}
 */
export function withLeasedFixtures(fn, options) {
  const fixtures = leaseFixtures(options);
  try {
    return fn(fixtures);
  } finally {
    try {
      releaseFixtures(fixtures, options);
    } catch (_) {
      // Release failures must not mask scenario assertion failures; operators reconcile via test-data TTL.
    }
  }
}

/**
 * Deterministic offline fixture ids for dry-run / unit structural checks (not for live load).
 * @param {string} seed
 * @param {string} [language]
 */
export function syntheticOfflineFixtures(seed, language) {
  const lang = language || "en";
  const safe = String(seed || "offline").replace(/[^a-zA-Z0-9_-]/g, "");
  return {
    leaseId: `offline-lease-${safe}`,
    account: {
      accountId: `00000000-0000-4000-8000-${pad12(safe + "acct")}`,
      alias: `syn_${safe}`,
      language: lang,
    },
    competition: {
      competitionVersionId: `00000000-0000-4000-8000-${pad12(safe + "comp")}`,
      slug: `comp-${safe}`,
      language: lang,
    },
    battle: {
      battleId: `00000000-0000-4000-8000-${pad12(safe + "btl")}`,
      language: lang,
    },
    language: lang,
    leasedAtMs: 0,
  };
}

function pad12(s) {
  const hex = Array.from(String(s))
    .map((ch) => ch.charCodeAt(0).toString(16).padStart(2, "0"))
    .join("")
    .slice(0, 12);
  return (hex + "000000000000").slice(0, 12);
}

export { envOptional };
