/**
 * WebSocket client command helpers for battle control load (ticket 2232).
 * Aligns with contracts/websocket/client-command-envelope.schema.json.
 * Server remains authoritative for sequence, scores, strikes and result (D-017).
 */

import { uuidV4 } from "./config.js";

export const WS_SCHEMA_VERSION = "1.0";

/**
 * Build a legal client command envelope.
 * @param {object} opts
 * @param {string} opts.type
 * @param {string} opts.battleId
 * @param {number} opts.expectedSequence
 * @param {object} [opts.payload]
 * @param {string} [opts.clientCommandId]
 * @param {string} [opts.schemaVersion]
 */
export function buildClientCommand(opts) {
  if (!opts || !opts.type || !opts.battleId) {
    throw new Error("buildClientCommand requires type and battleId");
  }
  const expectedSequence = Number(opts.expectedSequence);
  if (!Number.isFinite(expectedSequence) || expectedSequence < 0) {
    throw new Error("expectedSequence must be a non-negative integer");
  }
  return {
    schemaVersion: opts.schemaVersion || WS_SCHEMA_VERSION,
    clientCommandId: opts.clientCommandId || uuidV4(),
    type: opts.type,
    battleId: opts.battleId,
    expectedSequence,
    sentAt: opts.sentAt || new Date().toISOString(),
    payload: opts.payload || {},
  };
}

/** @param {string} battleId @param {number} expectedSequence @param {number} lastReceivedSequence */
export function heartbeatCommand(battleId, expectedSequence, lastReceivedSequence, clientState) {
  return buildClientCommand({
    type: "HEARTBEAT",
    battleId,
    expectedSequence,
    payload: {
      lastReceivedSequence: Number(lastReceivedSequence) || 0,
      clientState: clientState || "ACTIVE",
    },
  });
}

/** @param {string} battleId @param {number} expectedSequence @param {number} acknowledgedSequence */
export function ackCommand(battleId, expectedSequence, acknowledgedSequence) {
  return buildClientCommand({
    type: "ACK",
    battleId,
    expectedSequence,
    payload: {
      acknowledgedSequence: Number(acknowledgedSequence) || 0,
    },
  });
}

/**
 * MATCH_ACCEPT via WebSocket (REST AcceptMatch also exists).
 * @param {string} battleId
 * @param {number} expectedSequence
 * @param {{ matchId: string, decision?: string, expectedLeaseVersion?: number }} payload
 */
export function matchAcceptCommand(battleId, expectedSequence, payload) {
  return buildClientCommand({
    type: "MATCH_ACCEPT",
    battleId,
    expectedSequence,
    payload: {
      decision: (payload && payload.decision) || "ACCEPT",
      matchId: payload.matchId,
      expectedLeaseVersion: Number((payload && payload.expectedLeaseVersion) || 0),
    },
  });
}

/** NEXT_ROUND_READY — legal mid-battle command when state allows. */
export function nextRoundReadyCommand(battleId, expectedSequence, roundNumber, ready) {
  return buildClientCommand({
    type: "NEXT_ROUND_READY",
    battleId,
    expectedSequence,
    payload: {
      roundNumber: Number(roundNumber) || 1,
      ready: ready !== false,
    },
  });
}

/** LEAVE_BATTLE — clean disconnect path without report spam. */
export function leaveBattleCommand(battleId, expectedSequence, reason) {
  return buildClientCommand({
    type: "LEAVE_BATTLE",
    battleId,
    expectedSequence,
    payload: {
      reason: reason || "TECHNICAL",
      reportIntent: false,
    },
  });
}

/**
 * Parse server event for sequence tracking. Returns null if not JSON event.
 * @param {string} raw
 * @returns {{ sequence: number, type: string, payload: object } | null}
 */
export function parseServerEvent(raw) {
  if (!raw || typeof raw !== "string") {
    return null;
  }
  try {
    const json = JSON.parse(raw);
    if (!json || typeof json !== "object") {
      return null;
    }
    const sequence = Number(json.sequence);
    return {
      sequence: Number.isFinite(sequence) ? sequence : -1,
      type: String(json.type || json.eventType || ""),
      payload: json.payload || json,
      raw: json,
    };
  } catch (_) {
    return null;
  }
}

/**
 * Advance local expected sequence after receiving server event.
 * Clients ACK the received sequence; server owns authority.
 * @param {number} currentExpected
 * @param {number} receivedSequence
 */
export function nextExpectedSequence(currentExpected, receivedSequence) {
  const cur = Number(currentExpected) || 0;
  const recv = Number(receivedSequence);
  if (!Number.isFinite(recv) || recv < 0) {
    return cur;
  }
  return Math.max(cur, recv);
}

/**
 * WebSocket URL for authenticated battle control channel.
 * @param {{ wsBaseUrl: string, protocolVersion?: string }} cfg
 * @param {string} accessToken
 * @param {string} [battleId]
 */
export function battleWebSocketUrl(cfg, accessToken, battleId) {
  const base = (cfg.wsBaseUrl || "").replace(/\/$/, "");
  const path = battleId ? `/ws/battles/${encodeURIComponent(battleId)}` : "/ws";
  const q = [
    `access_token=${encodeURIComponent(accessToken || "")}`,
    `protocol=${encodeURIComponent(cfg.protocolVersion || "1")}`,
  ];
  // Prefer subprotocol auth when operators terminate tokens in headers; query is fallback for k6.
  return `${base}${path}?${q.join("&")}`;
}

/**
 * Legal command types allowed in load generators (no peer-score spam under load without harness).
 */
export const LEGAL_LOAD_COMMAND_TYPES = [
  "HEARTBEAT",
  "ACK",
  "MATCH_ACCEPT",
  "NEXT_ROUND_READY",
  "LEAVE_BATTLE",
  "DISCUSSION_READY",
  "ANSWER_STARTED",
  "ANSWER_COMPLETED",
];
