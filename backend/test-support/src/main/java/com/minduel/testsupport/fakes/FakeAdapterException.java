package com.minduel.testsupport.fakes;

import java.util.Objects;

/** Checked operational failure raised by fake external adapters under non-{@link FailureMode#NONE}. */
public final class FakeAdapterException extends RuntimeException {
    private final String adapter;
    private final FailureMode mode;

    public FakeAdapterException(String adapter, FailureMode mode, String message) {
        super(Objects.requireNonNull(message, "message"));
        this.adapter = Objects.requireNonNull(adapter, "adapter");
        this.mode = Objects.requireNonNull(mode, "mode");
    }

    public String adapter() {
        return adapter;
    }

    public FailureMode mode() {
        return mode;
    }
}
