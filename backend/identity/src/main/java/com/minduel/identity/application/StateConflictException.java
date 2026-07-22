package com.minduel.identity.application;

public final class StateConflictException extends RuntimeException {
    public StateConflictException() {
        super("Account state does not permit this operation");
    }
}
