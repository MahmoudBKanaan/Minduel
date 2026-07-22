package com.minduel;

import com.minduel.config.MinduelProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@SpringBootApplication
@EnableConfigurationProperties(MinduelProperties.class)
@EnableScheduling
@EnableTransactionManagement
public class MinduelApplication {
    public static void main(String[] args) {
        SpringApplication.run(MinduelApplication.class, args);
    }
}
