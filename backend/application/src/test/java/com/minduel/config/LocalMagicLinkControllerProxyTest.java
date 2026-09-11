package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.application.api.LocalMagicLinkController;
import jakarta.validation.ConstraintViolationException;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

class LocalMagicLinkControllerProxyTest {
    @Test
    void localControllerCanBeProxiedAndStillValidatesParameters() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource(
                    "local-account-test", java.util.Map.of("minduel.authentication.local-provider-enabled", "true")));
            context.registerBean(MethodValidationPostProcessor.class);
            context.registerBean(LocalMagicLinkCapture.class,
                    () -> new LocalMagicLinkCapture(Clock.systemUTC(), Duration.ofMinutes(10)));
            context.registerBean(LocalMagicLinkController.class);
            context.refresh();
            var controller = context.getBean(LocalMagicLinkController.class);
            assertTrue(AopUtils.isAopProxy(controller));
            assertThrows(ConstraintViolationException.class, () -> controller.take("not-email", "short"));
        }
    }
}
