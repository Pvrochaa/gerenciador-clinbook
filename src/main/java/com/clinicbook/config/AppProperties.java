package com.clinicbook.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(String publicBaseUrl, Jwt jwt, Booking booking, Mail mail, Reminders reminders) {

    public record Jwt(String secret, long expirationMinutes) {
    }

    public record Booking(int slotStepMinutes, int minNoticeMinutes, int maxDaysAhead) {
    }

    public record Mail(String from) {
    }

    public record Reminders(boolean enabled, long pollIntervalMs, int batchSize, int maxAttempts) {
    }
}
