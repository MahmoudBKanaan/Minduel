package com.minduel.testsupport.fakes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/** Shared failure-mode and call-log behaviour for Minduel fake adapters. */
abstract class AbstractFakeAdapter {
    private final String name;
    private final AtomicReference<FailureMode> mode = new AtomicReference<>(FailureMode.NONE);
    private final List<String> callLog = Collections.synchronizedList(new ArrayList<>());

    protected AbstractFakeAdapter(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    public final String name() {
        return name;
    }

    public final void setFailureMode(FailureMode failureMode) {
        mode.set(Objects.requireNonNull(failureMode, "failureMode"));
    }

    public final FailureMode failureMode() {
        return mode.get();
    }

    public final void reset() {
        mode.set(FailureMode.NONE);
        callLog.clear();
        clearAdapterState();
    }

    /** Subclasses clear adapter-specific captured state. Default is no-op. */
    protected void clearAdapterState() {
        // no-op
    }

    public final List<String> callLog() {
        synchronized (callLog) {
            return List.copyOf(callLog);
        }
    }

    protected final void record(String operation) {
        callLog.add(Objects.requireNonNull(operation, "operation"));
    }

    protected final void enforceSuccessPath(String operation) {
        record(operation);
        FailureMode current = mode.get();
        if (current == FailureMode.NONE) {
            return;
        }
        throw new FakeAdapterException(name, current, name + " " + operation + " failed: " + current);
    }
}
