package com.minduel.consent.application;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an operation that must pass {@link ConsentGuard} before proceeding (KB consent gates for
 * live queues, media, assessment and optional analytics).
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresConsent {
    ConsentGuard.Operation value();
}
