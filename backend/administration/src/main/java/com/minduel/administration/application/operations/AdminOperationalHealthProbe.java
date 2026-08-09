package com.minduel.administration.application.operations;

import java.util.Map;

/** Application-owned dependency and ephemeral-coordination health projection. */
@FunctionalInterface
public interface AdminOperationalHealthProbe {
    Map<String, Object> snapshot();
}
