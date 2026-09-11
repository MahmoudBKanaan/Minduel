/**
 * k6 scenario: battle control plane over WebSocket (ticket 2232).
 *
 * Journey share: 30% of integrated load (KB §30.4).
 * Opens authenticated WebSockets, executes legal battle commands with sequence
 * acknowledgement and reconnect. No AI scoring; server authority (D-010, D-017).
 * Does not upload answer audio (D-019).
 *
 * Run:
 *   k6 run tests/performance/k6/scenarios/battle-control.js
 */

import { check, sleep } from "k6";
import ws from "k6/ws";
import http from "k6/http";
import { Rate, Trend, Counter } from "k6/metrics";
import {
  loadConfig,
  websocketThresholds,
  uuidV4,
  participantWriteHeaders,
} from "../lib/config.js";
import {
  acquireSyntheticSession,
  ensureFreshSession,
} from "../lib/auth.js";
import { leaseFixtures, releaseFixtures } from "../lib/data.js";
import {
  battleWebSocketUrl,
  heartbeatCommand,
  ackCommand,
  nextRoundReadyCommand,
  leaveBattleCommand,
  parseServerEvent,
  nextExpectedSequence,
} from "../lib/ws.js";

const errorRate = new Rate("battle_control_errors");
const wsConnectMs = new Trend("battle_ws_connect_ms", true);
const cmdLatency = new Trend("battle_ws_command_ack_ms", true);
const reconnects = new Counter("battle_ws_reconnects");
const acksSent = new Counter("battle_ws_acks_sent");

const cfg = loadConfig();

export const options = {
  scenarios: {
    battle_control: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "2m", target: 20 },
        { duration: "5m", target: 60 },
        { duration: "2m", target: 0 },
      ],
      gracefulRampDown: "45s",
      tags: { journey: "battle_control", share: "0.30" },
    },
  },
  thresholds: {
    ...websocketThresholds(cfg),
    battle_control_errors: ["rate<0.05"],
    battle_ws_command_ack_ms: [
      `p(95)<${cfg.websocket.p95_ms}`,
      `p(99)<${cfg.websocket.p99_ms}`,
    ],
  },
  tags: {
    suite: "performance",
    scenario: "battle-control",
    ticket: "2232",
    kb: "30.4,22.3,14",
  },
};

/**
 * Run one WS session: connect → heartbeat → ack → optional next-round → leave.
 * @param {string} url
 * @param {string} battleId
 * @param {object} params
 */
export function runBattleSocketSession(url, battleId, params) {
  const started = Date.now();
  let expectedSequence = 0;
  let lastReceivedSequence = 0;
  let opened = false;

  const res = ws.connect(url, params || {}, function (socket) {
    opened = true;
    socket.on("open", () => {
      wsConnectMs.add(Date.now() - started);

      const hb = heartbeatCommand(battleId, expectedSequence, lastReceivedSequence, "ACTIVE");
      const t0 = Date.now();
      socket.send(JSON.stringify(hb));

      socket.setTimeout(() => {
        const ack = ackCommand(battleId, expectedSequence, lastReceivedSequence);
        socket.send(JSON.stringify(ack));
        acksSent.add(1);
        cmdLatency.add(Date.now() - t0);
      }, 50);

      socket.setTimeout(() => {
        const ready = nextRoundReadyCommand(battleId, expectedSequence, 1, true);
        socket.send(JSON.stringify(ready));
      }, 150);

      socket.setTimeout(() => {
        const leave = leaveBattleCommand(battleId, expectedSequence, "TECHNICAL");
        socket.send(JSON.stringify(leave));
        socket.close();
      }, 400);
    });

    socket.on("message", (raw) => {
      const evt = parseServerEvent(String(raw));
      if (!evt) {
        return;
      }
      if (evt.sequence >= 0) {
        lastReceivedSequence = evt.sequence;
        expectedSequence = nextExpectedSequence(expectedSequence, evt.sequence);
        const ack = ackCommand(battleId, expectedSequence, lastReceivedSequence);
        socket.send(JSON.stringify(ack));
        acksSent.add(1);
      }
    });

    socket.on("error", () => {
      errorRate.add(1);
    });

    socket.on("close", () => {
      /* normal */
    });

    socket.setTimeout(() => {
      try {
        socket.close();
      } catch (_) {
        /* ignore */
      }
    }, 5000);
  });

  const ok = check(res, {
    "ws status 101": (r) => r && r.status === 101,
  });
  if (!ok || !opened) {
    errorRate.add(1);
  }
  return { ok, expectedSequence, lastReceivedSequence };
}

export default function battleControlScenario() {
  let session;
  let fixtures;
  try {
    session = acquireSyntheticSession(cfg);
    fixtures = leaseFixtures({
      cfg,
      accessToken: session.accessToken,
      vuId: __VU,
      kinds: ["account", "battle"],
    });
  } catch (err) {
    errorRate.add(1);
    throw err;
  }

  try {
    session = ensureFreshSession(session, cfg);
    const battleId =
      (fixtures.battle && fixtures.battle.battleId) ||
      "00000000-0000-4000-8000-0000000000b1";

    // Optional REST snapshot warm-up (sequence baseline) before WS.
    const snap = http.get(
      `${cfg.apiBaseUrl}/battles/${battleId}/snapshot?afterSequence=0`,
      {
        headers: participantWriteHeaders(cfg, session.accessToken, uuidV4()),
        tags: { name: "battle_snapshot_warmup", step: "rest" },
      }
    );
    check(snap, {
      "snapshot 200/403/404": (r) =>
        r.status === 200 || r.status === 403 || r.status === 404,
    });

    const url = battleWebSocketUrl(cfg, session.accessToken, battleId);
    const params = {
      headers: {
        Authorization: `Bearer ${session.accessToken}`,
        "X-Minduel-Protocol-Version": cfg.protocolVersion || "1",
        "X-Correlation-Id": uuidV4(),
      },
      tags: { name: "battle_ws", step: "connect" },
    };

    runBattleSocketSession(url, battleId, params);

    // Reconnect path: second short session with RECONNECTING heartbeat state.
    if (__ITER % 3 === 0) {
      reconnects.add(1);
      sleep(0.1);
      const url2 = battleWebSocketUrl(cfg, session.accessToken, battleId);
      const started = Date.now();
      ws.connect(url2, params, function (socket) {
        socket.on("open", () => {
          wsConnectMs.add(Date.now() - started);
          socket.send(
            JSON.stringify(
              heartbeatCommand(battleId, 0, 0, "RECONNECTING")
            )
          );
          socket.setTimeout(() => {
            socket.send(JSON.stringify(ackCommand(battleId, 0, 0)));
            acksSent.add(1);
            socket.close();
          }, 100);
        });
        socket.setTimeout(() => socket.close(), 2000);
      });
    }

    sleep(0.2);
  } finally {
    if (fixtures) {
      releaseFixtures(fixtures, { cfg, accessToken: session && session.accessToken });
    }
  }
}
