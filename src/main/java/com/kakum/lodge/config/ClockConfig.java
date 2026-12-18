package com.kakum.lodge.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** "Today" is the lodge's date, in the time zone set by lodge.time-zone. */
@Configuration
@EnableConfigurationProperties(LodgeProperties.class)
public class ClockConfig {

    @Bean
    public Clock clock(LodgeProperties lodge) {
        return Clock.system(lodge.timeZone());
    }
}
