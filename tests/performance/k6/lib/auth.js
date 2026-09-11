/**
 * Synthetic participant session acquisition (ticket 2227).
 * Uses the approved test identity adapter — no embedded credentials in source.
 *
 * Required env (via secrets injection / k6 --env):
 *   MINDUEL_TEST_IDENTITY_URL or derived from MINDUEL_API_BASE_URL
 *   MINDUEL_TEST_CLIENT_ID / MINDUEL_TEST_CLIENT_SECRET  OR  MINDUEL_TEST_IDENTITY_TOKEN
 * Optional:
 *   MINDUEL_LANGUAGE (en|ar)
 */

import http from "k6/http";
import { check } from "k6";
import {
  loadConfig,
  participantHeaders,
  uuidV4,
  envOptional,
} from "./config.js";

/**
 * @typedef {object} SyntheticSession
 * @property {string} accessToken
 * @property {string} refreshToken
 * @property {string} accountId
 * @property {string} sessionId
 * @property {string} language
 * @property {number} expiresAtMs
 */

/**
 * Build Authorization for the test identity adapter without hard-coding secrets.
 * Prefers a short-lived identity token; falls back to client credentials from env.
 * @param {{ testIdentityToken?: string, testClientId?: string, testClientSecret?: string }} cfg
 * @returns {{ headers: Record<string, string>, body: object }}
 */
export function buildIdentityAdapterRequest(cfg) {
  const headers = {
    Accept: "application/json",
    "Content-Type": "application/json",
    "X-Correlation-Id": uuidV4(),
    "X-Minduel-Test-Adapter": "identity-v1",
  };

  if (cfg.testIdentityToken) {
    headers.Authorization = `Bearer ${cfg.testIdentityToken}`;
    return {
      headers,
      body: {
        grant_type: "test_identity_token",
        language: cfg.language || "en",
        purpose: "performance_load",
      },
    };
  }

  if (cfg.testClientId && cfg.testClientSecret) {
    // Client secret is read only from runtime env — never literals in this file.
    return {
      headers,
      body: {
        grant_type: "client_credentials",
        client_id: cfg.testClientId,
        client_secret: cfg.testClientSecret,
        language: cfg.language || "en",
        purpose: "performance_load",
        scope: "participant synthetic",
      },
    };
  }

  throw new Error(
    "Test identity adapter credentials missing. Inject MINDUEL_TEST_IDENTITY_TOKEN " +
      "or MINDUEL_TEST_CLIENT_ID + MINDUEL_TEST_CLIENT_SECRET from a secrets manager."
  );
}

/**
 * Parse session payload from identity adapter or refresh endpoint.
 * @param {object} json
 * @param {string} language
 * @returns {SyntheticSession}
 */
export function parseSessionPayload(json, language) {
  if (!json || typeof json !== "object") {
    throw new Error("Identity adapter returned empty body");
  }
  const accessToken = json.access_token || json.accessToken;
  const refreshToken = json.refresh_token || json.refreshToken || "";
  const accountId = json.account_id || json.accountId || json.sub || "";
  const sessionId = json.session_id || json.sessionId || "";
  const expiresIn = Number(json.expires_in || json.expiresIn || 3600);
  if (!accessToken) {
    throw new Error("Identity adapter response missing access_token");
  }
  return {
    accessToken: String(accessToken),
    refreshToken: String(refreshToken),
    accountId: String(accountId),
    sessionId: String(sessionId),
    language: language || "en",
    expiresAtMs: Date.now() + Math.max(60, expiresIn - 30) * 1000,
  };
}

/**
 * Acquire a synthetic participant session via the test identity adapter.
 * @param {ReturnType<typeof loadConfig>} [cfg]
 * @returns {SyntheticSession}
 */
export function acquireSyntheticSession(cfg) {
  const config = cfg || loadConfig();
  const { headers, body } = buildIdentityAdapterRequest({
    testIdentityToken: config.testIdentityToken,
    testClientId: config.testClientId,
    testClientSecret: config.testClientSecret,
    language: config.language,
  });

  const url = `${config.testIdentityUrl}/sessions`;
  const res = http.post(url, JSON.stringify(body), {
    headers,
    tags: { name: "test_identity_acquire", journey: "auth" },
  });

  const ok = check(res, {
    "identity adapter status 200/201": (r) => r.status === 200 || r.status === 201,
  });
  if (!ok) {
    throw new Error(`Test identity adapter failed: HTTP ${res.status}`);
  }

  let json;
  try {
    json = res.json();
  } catch (_) {
    throw new Error("Test identity adapter returned non-JSON body");
  }
  return parseSessionPayload(json, config.language);
}

/**
 * Refresh access token without re-embedding static credentials.
 * Uses refresh_token from the prior session only.
 * @param {SyntheticSession} session
 * @param {ReturnType<typeof loadConfig>} [cfg]
 * @returns {SyntheticSession}
 */
export function refreshSyntheticSession(session, cfg) {
  const config = cfg || loadConfig();
  if (!session || !session.refreshToken) {
    // Fall back to full acquire when refresh is unavailable (adapter may issue non-refreshable tokens).
    return acquireSyntheticSession(config);
  }

  const url = `${config.apiBaseUrl}/auth/refresh`;
  const headers = participantHeaders(config, "", uuidV4());
  const body = JSON.stringify({
    refresh_token: session.refreshToken,
  });

  const res = http.post(url, body, {
    headers,
    tags: { name: "auth_refresh", journey: "auth" },
  });

  const ok = check(res, {
    "refresh status 200": (r) => r.status === 200,
  });
  if (!ok) {
    // Soft recovery: re-acquire through test adapter rather than failing the whole test run hard.
    return acquireSyntheticSession(config);
  }

  let json;
  try {
    json = res.json();
  } catch (_) {
    return acquireSyntheticSession(config);
  }

  const next = parseSessionPayload(json, session.language || config.language);
  return {
    ...next,
    accountId: next.accountId || session.accountId,
    sessionId: next.sessionId || session.sessionId,
    refreshToken: next.refreshToken || session.refreshToken,
  };
}

/**
 * Ensure session is valid for the next request; refresh if near expiry.
 * @param {SyntheticSession} session
 * @param {ReturnType<typeof loadConfig>} [cfg]
 * @returns {SyntheticSession}
 */
export function ensureFreshSession(session, cfg) {
  if (!session) {
    return acquireSyntheticSession(cfg);
  }
  if (Date.now() >= (session.expiresAtMs || 0)) {
    return refreshSyntheticSession(session, cfg);
  }
  return session;
}

/**
 * Headers for an authenticated participant call.
 * @param {SyntheticSession} session
 * @param {ReturnType<typeof loadConfig>} [cfg]
 * @param {string} [correlationId]
 */
export function sessionHeaders(session, cfg, correlationId) {
  const config = cfg || loadConfig();
  return participantHeaders(config, session.accessToken, correlationId);
}

/**
 * Unit-testable guard: source and config must not contain literal production secrets.
 * Runtime always reads from envOptional / cfg fields populated by loadConfig.
 */
export function credentialsSourcePolicy() {
  return {
    embedded_client_secret_forbidden: true,
    embedded_password_forbidden: true,
    sources: ["MINDUEL_TEST_IDENTITY_TOKEN", "MINDUEL_TEST_CLIENT_ID", "MINDUEL_TEST_CLIENT_SECRET"],
    adapter: "test_identity_v1",
  };
}

// Re-export envOptional for scenarios that need optional flags without re-importing config.
export { envOptional };
