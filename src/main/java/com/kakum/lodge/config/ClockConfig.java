package com.kakum.lodge.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** "Today" is always the lodge's local date, never the server machine's time zone. */
@Configuration
public class ClockConfig {

    public static final ZoneId LODGE_ZONE = ZoneId.of("Africa/Accra");

    @Bean
    public Clock clock() {
        return Clock.system(LODGE_ZONE);
    }
}
