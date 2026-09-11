/**
 * Integrated mixed-launch workload (ticket 2236).
 *
 * Virtual-user shares from KB §30.4:
 *   30% catalogue browse
 *   20% random queue
 *   10% competition queue
 *   30% battle control
 *   5%  profile / privacy
 *   3%  safety / support
 *   2%  administration
 *
 * Peak concurrent VUs default to 100 so integer shares match percentages exactly.
 * Override with MINDUEL_PERF_MIXED_PEAK_VUS (must be >= 100 for exact integer weights).
 *
 * Run:
 *   k6 run tests/performance/workloads/mixed-launch.js
 */

import {
  loadConfig,
  JOURNEY_MIX,
  restReadHttpThresholds,
  restWriteHttpThresholds,
  websocketThresholds,
  envOptional,
} from "../k6/lib/config.js";

import catalogueBrowse from "../k6/scenarios/catalogue-browse.js";
import randomQueue from "../k6/scenarios/random-queue.js";
import competitionQueue from "../k6/scenarios/competition-queue.js";
import battleControl from "../k6/scenarios/battle-control.js";
import profilePrivacy from "../k6/scenarios/profile-privacy.js";
import safetyOperations from "../k6/scenarios/safety-operations.js";
import adminContent from "../k6/scenarios/admin-content.js";

const cfg = loadConfig();

/**
 * Canonical journey mix (must match KB §30.4 and JOURNEY_MIX).
 */
export const MIXED_LAUNCH_SHARES = {
  catalogue_browse: 0.3,
  random_queue: 0.2,
  competition_queue: 0.1,
  battle_control: 0.3,
  profile_privacy: 0.05,
  safety_support: 0.03,
  administration: 0.02,
};

/**
 * @param {number} peakVus
 * @param {typeof MIXED_LAUNCH_SHARES} [shares]
 * @returns {Record<string, number>}
 */
export function vuAllocations(peakVus, shares) {
  const peak = Math.max(1, Number(peakVus) || 100);
  const s = shares || MIXED_LAUNCH_SHARES;
  const keys = Object.keys(s);
  // Largest-remainder method so integer VUs sum exactly to peak.
  const rows = keys.map((key) => {
    const exact = s[key] * peak;
    return { key, floor: Math.floor(exact), frac: exact - Math.floor(exact) };
  });
  let assigned = rows.reduce((a, r) => a + r.floor, 0);
  const byFrac = rows.slice().sort((a, b) => b.frac - a.frac || a.key.localeCompare(b.key));
  let idx = 0;
  while (assigned < peak) {
    byFrac[idx % byFrac.length].floor += 1;
    assigned += 1;
    idx += 1;
  }
  const out = {};
  for (const r of rows) {
    out[r.key] = r.floor;
  }
  return out;
}

/**
 * Validate shares sum to 1.0 within epsilon.
 * @param {Record<string, number>} shares
 */
export function assertSharesSumToOne(shares) {
  const sum = Object.values(shares).reduce((a, b) => a + b, 0);
  if (Math.abs(sum - 1) > 1e-9) {
    throw new Error(`Journey shares must sum to 1.0 (got ${sum})`);
  }
  return true;
}

assertSharesSumToOne(MIXED_LAUNCH_SHARES);

// Align with config.JOURNEY_MIX field names
export function assertMatchesConfigJourneyMix() {
  const mapping = [
    ["catalogue_browse", "catalogue_browse"],
    ["random_queue", "random_queue"],
    ["competition_queue", "competition_queue"],
    ["battle_control", "battle_control"],
    ["profile_privacy", "profile_privacy"],
    ["safety_support", "report_support"],
    ["administration", "administration"],
  ];
  for (const [mixKey, cfgKey] of mapping) {
    const a = MIXED_LAUNCH_SHARES[mixKey];
    const b = JOURNEY_MIX[cfgKey];
    if (Math.abs(a - b) > 1e-9) {
      throw new Error(`Share mismatch ${mixKey}: mixed=${a} config=${b}`);
    }
  }
  return true;
}

assertMatchesConfigJourneyMix();

const peakVus = Math.max(
  50,
  Number(envOptional("MINDUEL_PERF_MIXED_PEAK_VUS") || "100")
);
const alloc = vuAllocations(peakVus, MIXED_LAUNCH_SHARES);
const steadyMinutes = envOptional("MINDUEL_PERF_MIXED_STEADY_MIN") || "10";

function rampStages(target) {
  const t = Math.max(1, target);
  return [
    { duration: "2m", target: Math.max(1, Math.ceil(t * 0.4)) },
    { duration: `${steadyMinutes}m`, target: t },
    { duration: "2m", target: 0 },
  ];
}

export const options = {
  scenarios: {
    catalogue_browse: {
      executor: "ramping-vus",
      exec: "runCatalogueBrowse",
      startVUs: 0,
      stages: rampStages(alloc.catalogue_browse),
      gracefulRampDown: "30s",
      tags: { journey: "catalogue_browse", share: "0.30" },
    },
    random_queue: {
      executor: "ramping-vus",
      exec: "runRandomQueue",
      startVUs: 0,
      stages: rampStages(alloc.random_queue),
      gracefulRampDown: "30s",
      tags: { journey: "random_queue", share: "0.20" },
    },
    competition_queue: {
      executor: "ramping-vus",
      exec: "runCompetitionQueue",
      startVUs: 0,
      stages: rampStages(alloc.competition_queue),
      gracefulRampDown: "30s",
      tags: { journey: "competition_queue", share: "0.10" },
    },
    battle_control: {
      executor: "ramping-vus",
      exec: "runBattleControl",
      startVUs: 0,
      stages: rampStages(alloc.battle_control),
      gracefulRampDown: "45s",
      tags: { journey: "battle_control", share: "0.30" },
    },
    profile_privacy: {
      executor: "ramping-vus",
      exec: "runProfilePrivacy",
      startVUs: 0,
      stages: rampStages(alloc.profile_privacy),
      gracefulRampDown: "30s",
      tags: { journey: "profile_privacy", share: "0.05" },
    },
    safety_support: {
      executor: "ramping-vus",
      exec: "runSafetyOperations",
      startVUs: 0,
      stages: rampStages(alloc.safety_support),
      gracefulRampDown: "30s",
      tags: { journey: "report_support", share: "0.03" },
    },
    administration: {
      executor: "ramping-vus",
      exec: "runAdminContent",
      startVUs: 0,
      stages: rampStages(alloc.administration),
      gracefulRampDown: "20s",
      tags: { journey: "administration", share: "0.02" },
    },
  },
  thresholds: {
    ...restReadHttpThresholds(cfg),
    ...restWriteHttpThresholds(cfg),
    ...websocketThresholds(cfg),
    http_req_failed: ["rate<0.05"],
  },
  summaryTrendStats: ["avg", "min", "med", "p(90)", "p(95)", "p(99)", "max"],
  tags: {
    suite: "performance",
    workload: "mixed-launch",
    ticket: "2236",
    kb: "30.4",
    peak_vus: String(peakVus),
  },
};

export function runCatalogueBrowse() {
  catalogueBrowse();
}
export function runRandomQueue() {
  randomQueue();
}
export function runCompetitionQueue() {
  competitionQueue();
}
export function runBattleControl() {
  battleControl();
}
export function runProfilePrivacy() {
  profilePrivacy();
}
export function runSafetyOperations() {
  safetyOperations();
}
export function runAdminContent() {
  adminContent();
}

export function setup() {
  return {
    peakVus,
    allocations: alloc,
    shares: MIXED_LAUNCH_SHARES,
    evidence:
      "build/evidence/performance/mixed-launch/ — required for Performance release gate",
    note: "Synthetic data only; production blocked unless ALLOW_PRODUCTION_LOAD_TEST=true",
  };
}
