package com.minduel.config;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Process-local admission control for new queue/match work. Cleared during graceful shutdown so
 * active battles can finish without accepting new matchmaking load.
 */
public final class LiveWorkAdmission {
    private final AtomicBoolean acceptingNewWork = new AtomicBoolean(true);

    public boolean isAcceptingNewWork() {
        return acceptingNewWork.get();
    }

    /** Stops queue joins, match/battle assignments and new WebSocket upgrades. */
    public void stopNewLiveWork() {
        acceptingNewWork.set(false);
    }

    public void stopNewQueueAndMatchWork() {
        stopNewLiveWork();
    }

    public void resume() {
        acceptingNewWork.set(true);
    }

    public void requireAccepting(String operation) {
        if (!isAcceptingNewWork()) {
            throw new IllegalStateException(
                    "Service is draining; new " + operation + " work is not accepted");
        }
    }
}
