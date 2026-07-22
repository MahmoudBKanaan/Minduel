package com.minduel.identity.application;

public final class ObjectForbiddenException extends RuntimeException {
    public ObjectForbiddenException() {
        super("The requested operation is forbidden");
    }
}
