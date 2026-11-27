package com.example.clinic2.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.LocalTime;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.scheduling")
public class AppSchedulingProperties {
    private int slotMinutes = 30;
    private LocalTime startTime = LocalTime.of(9, 0);
    private LocalTime endTime = LocalTime.of(17, 0);
    private int maxDaysAhead = 90;
}
