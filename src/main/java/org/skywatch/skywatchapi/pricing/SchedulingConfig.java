package org.skywatch.skywatchapi.pricing;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration // tells springboot that this class has some settings
@EnableScheduling// turn on the timer engine in springboot
public class SchedulingConfig {}

// looks in the entre project for a method that has @Scheduled annotatoin and starts the timeers
