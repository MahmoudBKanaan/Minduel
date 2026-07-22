package com.minduel;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.annotation.EnableTransactionManagement;

final class MinduelApplicationTest {
    @Test
    void enablesRequiredApplicationInfrastructure() {
        assertTrue(MinduelApplication.class.isAnnotationPresent(EnableConfigurationProperties.class));
        assertTrue(MinduelApplication.class.isAnnotationPresent(EnableScheduling.class));
        assertTrue(MinduelApplication.class.isAnnotationPresent(EnableTransactionManagement.class));
    }
}
