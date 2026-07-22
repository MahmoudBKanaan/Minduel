package com.minduel.config;

import java.time.Duration;

/** Durable boundary used by graceful shutdown before process termination. */
public interface BattleDrainPort {
    void markInstanceDraining();

    /** Waits for active work to finish up to the drain period, then verifies reconstructable state. */
    boolean awaitActiveBattlesDurable(Duration drainPeriod);

    void markInstanceTerminated();
}
