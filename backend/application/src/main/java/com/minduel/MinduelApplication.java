package com.minduel;

import com.minduel.config.MinduelProperties;
import com.minduel.config.RuntimeProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@SpringBootApplication
@EnableConfigurationProperties({
    MinduelProperties.class,
    RuntimeProperties.Database.class,
    RuntimeProperties.Redis.class,
    RuntimeProperties.Authentication.class,
    RuntimeProperties.WebSocket.class,
    RuntimeProperties.LiveKit.class,
    RuntimeProperties.Turn.class,
    RuntimeProperties.Mail.class,
    RuntimeProperties.FeatureFlags.class,
    RuntimeProperties.Origins.class,
    RuntimeProperties.Admin.class,
    RuntimeProperties.OperationalLimits.class
})
@EnableScheduling
@EnableTransactionManagement
public class MinduelApplication {
    public static void main(String[] args) {
        SpringApplication.run(MinduelApplication.class, args);
    }
}
