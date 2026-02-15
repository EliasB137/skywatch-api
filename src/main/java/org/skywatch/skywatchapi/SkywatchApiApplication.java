package org.skywatch.skywatchapi;

import org.skywatch.skywatchapi.notifications.NotificationProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(NotificationProperties.class)
public class SkywatchApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(SkywatchApiApplication.class, args);
    }
}
