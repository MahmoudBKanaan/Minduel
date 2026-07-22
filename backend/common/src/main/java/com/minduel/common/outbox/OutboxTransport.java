package com.minduel.common.outbox;

/** Downstream publisher for claimed outbox events (broker, webhook, etc.). */
@FunctionalInterface
public interface OutboxTransport {
    void publish(OutboxEvent event) throws Exception;
}
