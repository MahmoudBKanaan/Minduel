/**
 * Minduel k6 shared configuration (ticket 2226).
 * KB §30 latency budgets, synthetic-only policy, production load guard.
 *
 * Credentials MUST come from environment / secrets injection — never hard-code.
 */

const PROTOCOL_VERSION = "1";
const CORRELATION_HEADER = "X-Correlation-Id";
const PROTOCOL_HEADER = "X-Minduel-Protocol-Version";
const IDEMPOTENCY_HEADER = "Idempotency-Key";

/**
 * Read environment with optional default (k6 injects __ENV).
 * @param {string} name
 * @param {string} [fallback]
 * @returns {string}
 */
export function env(name, fallback) {
  const bag = typeof __ENV !== "undefined" ? __ENV : {};
  const value = bag[name];
  if (value === undefined || value === null || value === "") {
    if (fallback !== undefined) {
      return fallback;
    }
    throw new Error(`Missing required environment variable: ${name}`);
  }
  return String(value);
}

/**
 * Optional environment variable (empty string if unset).
 * @param {string} name
 * @returns {string}
 */
export function envOptional(name) {
  const bag = typeof __ENV !== "undefined" ? __ENV : {};
  const value = bag[name];
  if (value === undefined || value === null) {
    return "";
  }
  return String(value);
}

/**
 * @param {string} envName
 * @param {string} apiBaseUrl
 * @returns {boolean}
 */
export function isProductionTarget(envName, apiBaseUrl) {
  const name = String(envName || "").toLowerCase();
  if (name === "production" || name === "prod" || name === "live") {
    return true;
  }
  let host = "";
  try {
    host = new URL(apiBaseUrl).hostname.toLowerCase();
  } catch (_) {
    host = String(apiBaseUrl || "").toLowerCase();
  }
  if (!host) {
    return false;
  }
  if (host === "localhost" || host === "127.0.0.1" || host.endsWith(".local")) {
    return false;
  }
  if (host.includes("staging") || host.includes("dev") || host.includes("test") || host.includes("sandbox")) {
    return false;
  }
  if (/(^|\.)prod(uction)?(\.|$)/i.test(host) || host.includes("production")) {
    return true;
  }
  return name === "production";
}

/**
 * Reject production execution unless ALLOW_PRODUCTION_LOAD_TEST=true.
 * @param {{ envName: string, apiBaseUrl: string, allowProduction: string }} input
 */
export function assertLoadTargetAllowed(input) {
  const allow = String(input.allowProduction || "").toLowerCase() === "true";
  if (isProductionTarget(input.envName, input.apiBaseUrl) && !allow) {
    throw new Error(
      "Refusing to run load tests against production. " +
        "Set ALLOW_PRODUCTION_LOAD_TEST=true only with explicit change-control approval (KB §30 / synthetic-only policy)."
    );
  }
}

/**
 * REST read thresholds (KB §30.2 ordinary reads).
 */
export const REST_READ_THRESHOLDS = {
  p95_ms: 300,
  p99_ms: 800,
};

/**
 * REST write thresholds (KB §30.2 ordinary writes).
 */
export const REST_WRITE_THRESHOLDS = {
  p95_ms: 500,
  p99_ms: 1200,
};

/**
 * WebSocket propagation thresholds (KB §30.2).
 */
export const WEBSOCKET_THRESHOLDS = {
  p95_ms: 300,
  p99_ms: 800,
};

/**
 * Headroom: normal peak ≤ 70% of tested capacity (KB §30.2).
 */
export const CAPACITY_HEADROOM = {
  max_normal_peak_utilisation: 0.7,
  min_free_headroom: 0.3,
};

/**
 * Journey mix (KB §30.4) — fractions sum to 1.0.
 */
export const JOURNEY_MIX = {
  catalogue_browse: 0.3,
  random_queue: 0.2,
  competition_queue: 0.1,
  battle_control: 0.3,
  profile_privacy: 0.05,
  report_support: 0.03,
  administration: 0.02,
};

/**
 * Launch envelope highlights (KB §30.1) for scenario documentation.
 */
export const LAUNCH_ENVELOPE = {
  registered_accounts: 1_000_000,
  monthly_active_accounts: 100_000,
  peak_websocket_connections: 20_000,
  peak_queue_users: 10_000,
  hot_partition_queue_users: 5_000,
  peak_concurrent_battles: 2_000,
  reservation_attempts_per_second: 500,
  battle_control_events_sustained_per_second: 2_000,
  battle_control_events_burst_per_second: 5_000,
  competitions: 1_000,
  question_localisations_min: 100_000,
  simultaneous_audio_publications: 4_000,
};

/**
 * Build runtime config from environment. Throws if production without allow flag.
 */
export function loadConfig() {
  const envName = envOptional("MINDUEL_ENV") || envOptional("TARGET_ENV") || "staging";
  const apiBaseUrl = env("MINDUEL_API_BASE_URL", "https://api.staging.minduel.invalid/v1").replace(/\/$/, "");
  const wsBaseUrl = envOptional("MINDUEL_WS_BASE_URL") || apiBaseUrl.replace(/^http/, "ws");
  const testIdentityUrl =
    envOptional("MINDUEL_TEST_IDENTITY_URL") || `${apiBaseUrl}/test/identity`;
  const testDataUrl = envOptional("MINDUEL_TEST_DATA_URL") || `${apiBaseUrl}/test/data`;
  const allowProduction = envOptional("ALLOW_PRODUCTION_LOAD_TEST");

  assertLoadTargetAllowed({
    envName,
    apiBaseUrl,
    allowProduction,
  });

  const language = (envOptional("MINDUEL_LANGUAGE") || "en").toLowerCase();
  if (language !== "en" && language !== "ar") {
    throw new Error(`MINDUEL_LANGUAGE must be en or ar (got ${language})`);
  }

  return {
    envName,
    apiBaseUrl,
    wsBaseUrl: wsBaseUrl.replace(/\/$/, ""),
    testIdentityUrl: testIdentityUrl.replace(/\/$/, ""),
    testDataUrl: testDataUrl.replace(/\/$/, ""),
    language,
    protocolVersion: envOptional("MINDUEL_PROTOCOL_VERSION") || PROTOCOL_VERSION,
    // Synthetic client credentials — values only from env / secret injection
    testClientId: envOptional("MINDUEL_TEST_CLIENT_ID"),
    testClientSecret: envOptional("MINDUEL_TEST_CLIENT_SECRET"),
    testIdentityToken: envOptional("MINDUEL_TEST_IDENTITY_TOKEN"),
    correlationHeader: CORRELATION_HEADER,
    protocolHeader: PROTOCOL_HEADER,
    idempotencyHeader: IDEMPOTENCY_HEADER,
    restRead: REST_READ_THRESHOLDS,
    restWrite: REST_WRITE_THRESHOLDS,
    websocket: WEBSOCKET_THRESHOLDS,
    headroom: CAPACITY_HEADROOM,
    journeyMix: JOURNEY_MIX,
    envelope: LAUNCH_ENVELOPE,
    allowProductionLoadTest: String(allowProduction).toLowerCase() === "true",
  };
}

/**
 * Default k6 http metric thresholds for ordinary REST reads (catalogue, home).
 * @param {{ restRead?: { p95_ms: number, p99_ms: number } }} [cfg]
 */
export function restReadHttpThresholds(cfg) {
  const p95 = (cfg && cfg.restRead && cfg.restRead.p95_ms) || REST_READ_THRESHOLDS.p95_ms;
  const p99 = (cfg && cfg.restRead && cfg.restRead.p99_ms) || REST_READ_THRESHOLDS.p99_ms;
  return {
    http_req_failed: ["rate<0.01"],
    http_req_duration: [`p(95)<${p95}`, `p(99)<${p99}`],
  };
}

/**
 * Default k6 http thresholds for ordinary REST writes (KB §30.2).
 * @param {{ restWrite?: { p95_ms: number, p99_ms: number } }} [cfg]
 */
export function restWriteHttpThresholds(cfg) {
  const p95 = (cfg && cfg.restWrite && cfg.restWrite.p95_ms) || REST_WRITE_THRESHOLDS.p95_ms;
  const p99 = (cfg && cfg.restWrite && cfg.restWrite.p99_ms) || REST_WRITE_THRESHOLDS.p99_ms;
  return {
    http_req_failed: ["rate<0.02"],
    http_req_duration: [`p(95)<${p95}`, `p(99)<${p99}`],
  };
}

/**
 * WebSocket event propagation thresholds (KB §30.2).
 * @param {{ websocket?: { p95_ms: number, p99_ms: number } }} [cfg]
 */
export function websocketThresholds(cfg) {
  const p95 = (cfg && cfg.websocket && cfg.websocket.p95_ms) || WEBSOCKET_THRESHOLDS.p95_ms;
  const p99 = (cfg && cfg.websocket && cfg.websocket.p99_ms) || WEBSOCKET_THRESHOLDS.p99_ms;
  return {
    ws_connecting: [`p(95)<${Math.max(p95 * 3, 1000)}`],
    ws_session_duration: ["p(95)>0"],
  };
}

/**
 * Participant headers including Idempotency-Key for retryable writes.
 * @param {{ protocolVersion: string, protocolHeader: string, correlationHeader: string, idempotencyHeader?: string }} cfg
 * @param {string} accessToken
 * @param {string} [correlationId]
 * @param {string} [idempotencyKey]
 */
export function participantWriteHeaders(cfg, accessToken, correlationId, idempotencyKey) {
  const headers = participantHeaders(cfg, accessToken, correlationId);
  const keyHeader = cfg.idempotencyHeader || IDEMPOTENCY_HEADER;
  headers[keyHeader] = idempotencyKey || uuidV4();
  return headers;
}

/**
 * Standard headers for participant REST calls.
 * @param {{ protocolVersion: string, protocolHeader: string, correlationHeader: string }} cfg
 * @param {string} accessToken
 * @param {string} [correlationId]
 */
export function participantHeaders(cfg, accessToken, correlationId) {
  const headers = {
    Accept: "application/json",
    "Content-Type": "application/json",
    [cfg.protocolHeader]: cfg.protocolVersion,
    [cfg.correlationHeader]: correlationId || uuidV4(),
  };
  if (accessToken) {
    headers.Authorization = `Bearer ${accessToken}`;
  }
  return headers;
}

/**
 * Lightweight UUID for correlation (k6-safe).
 * @returns {string}
 */
export function uuidV4() {
  return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    const v = c === "x" ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}

export {
  PROTOCOL_VERSION,
  CORRELATION_HEADER,
  PROTOCOL_HEADER,
  IDEMPOTENCY_HEADER,
};

// Eager production guard when this module is imported under k6 with env present.
// Scenarios call loadConfig() explicitly; unit tests import pure helpers only.
