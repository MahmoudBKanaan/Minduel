package com.minduel.config;

import java.time.Duration;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.web.filter.OncePerRequestFilter;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.Shutdown;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * Graceful process exit for Minduel (KB reliability / D-017 server authority):
 *
 * <ol>
 *   <li>Stop admitting new queue / match work
 *   <li>Drain HTTP (and WebSocket upgrade) work via graceful server shutdown
 *   <li>Preserve active battle state (do not force-terminate battles; durable state remains in
 *       PostgreSQL / authoritative battle module)
 * </ol>
 */
@Configuration
public class GracefulShutdownConfig {
    public static final Duration DEFAULT_DRAIN_TIMEOUT = Duration.ofSeconds(60);

    @Bean
    LiveWorkAdmission liveWorkAdmission() {
        return new LiveWorkAdmission();
    }

    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> minduelGracefulHttpShutdown() {
        return factory -> factory.setShutdown(Shutdown.GRACEFUL);
    }

    @Bean
    GracefulShutdownCoordinator gracefulShutdownCoordinator(
            LiveWorkAdmission admission, BattleDrainPort battleDrain) {
        return new GracefulShutdownCoordinator(admission, battleDrain, DEFAULT_DRAIN_TIMEOUT);
    }

    @Bean
    FilterRegistrationBean<OncePerRequestFilter> drainAdmissionFilter(LiveWorkAdmission admission) {
        OncePerRequestFilter filter = new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(
                    HttpServletRequest request,
                    HttpServletResponse response,
                    jakarta.servlet.FilterChain chain)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                if (!admission.isAcceptingNewWork() && isNewLiveWork(request)) {
                    response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                    response.setHeader("Retry-After", "60");
                    return;
                }
                chain.doFilter(request, response);
            }
        };
        FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setName("minduelDrainAdmissionFilter");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        return registration;
    }

    static boolean isNewLiveWork(HttpServletRequest request) {
        String path = request.getRequestURI();
        String upgrade = request.getHeader("Upgrade");
        if (upgrade != null && "websocket".equalsIgnoreCase(upgrade)) {
            return true;
        }
        if (path == null) return false;
        return path.endsWith("/queues/random")
                || path.endsWith("/queues/competition")
                || (path.contains("/matches/") && path.endsWith("/accept"));
    }

    /**
     * Coordinates shutdown phases. Invoked early on context close and exposes state for tests /
     * readiness gates.
     */
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public static final class GracefulShutdownCoordinator
            implements ApplicationListener<ContextClosedEvent> {
        private static final Logger log = LoggerFactory.getLogger(GracefulShutdownCoordinator.class);

        private final LiveWorkAdmission admission;
        private final BattleDrainPort battleDrain;
        private final Duration drainTimeout;
        private final AtomicBoolean shutdownStarted = new AtomicBoolean(false);
        private final AtomicBoolean newWorkStopped = new AtomicBoolean(false);
        private final AtomicBoolean httpDrainRequested = new AtomicBoolean(false);
        private final AtomicBoolean battleStatePreservationRequested = new AtomicBoolean(false);
        private final AtomicReference<String> lastPhase = new AtomicReference<>("RUNNING");

        public GracefulShutdownCoordinator(
                LiveWorkAdmission admission, BattleDrainPort battleDrain, Duration drainTimeout) {
            this.admission = admission;
            this.battleDrain = battleDrain;
            this.drainTimeout = drainTimeout;
        }

        @Override
        public void onApplicationEvent(ContextClosedEvent event) {
            beginShutdown();
        }

        /** Idempotent shutdown sequence for container SIGTERM / context close. */
        public void beginShutdown() {
            if (!shutdownStarted.compareAndSet(false, true)) {
                return;
            }
            lastPhase.set("DRAINING");
            battleDrain.markInstanceDraining();
            admission.stopNewLiveWork();
            newWorkStopped.set(true);
            log.info("Graceful shutdown: new queue/match work stopped");

            lastPhase.set("DRAIN_HTTP_WEBSOCKET");
            httpDrainRequested.set(true);
            // Spring Boot graceful Tomcat shutdown drains in-flight HTTP/WebSocket requests up to
            // spring.lifecycle.timeout-per-shutdown-phase (configured in application yaml).
            log.info(
                    "Graceful shutdown: HTTP/WebSocket drain requested (timeout={})",
                    drainTimeout);

            lastPhase.set("WAIT_DURABLE_BATTLE_STATE");
            battleStatePreservationRequested.set(true);
            if (!battleDrain.awaitActiveBattlesDurable(drainTimeout)) {
                lastPhase.set("BLOCKED_UNDURABLE_BATTLE_STATE");
                throw new IllegalStateException("Refusing clean termination: active battle state is not durable");
            }
            battleDrain.markInstanceTerminated();
            log.info("Graceful shutdown: active battles drained or confirmed reconstructable from PostgreSQL");

            lastPhase.set("EXIT_READY");
        }

        public boolean isShutdownStarted() {
            return shutdownStarted.get();
        }

        public boolean isNewWorkStopped() {
            return newWorkStopped.get();
        }

        public boolean isHttpDrainRequested() {
            return httpDrainRequested.get();
        }

        public boolean isBattleStatePreservationRequested() {
            return battleStatePreservationRequested.get();
        }

        public String lastPhase() {
            return lastPhase.get();
        }

        public Duration drainTimeout() {
            return drainTimeout;
        }
    }
}
