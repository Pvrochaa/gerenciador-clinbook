package com.clinicbook.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(String publicBaseUrl, Jwt jwt, Booking booking, Mail mail, Reminders reminders,
                            RateLimit rateLimit) {

    public record Jwt(String secret, long expirationMinutes) {
    }

    /** maxActivePerClient: consultas futuras agendadas por cliente (e-mail) na mesma clínica. */
    public record Booking(int slotStepMinutes, int minNoticeMinutes, int maxDaysAhead, int maxActivePerClient) {
    }

    public record Mail(String from) {
    }

    public record Reminders(boolean enabled, long pollIntervalMs, int batchSize, int maxAttempts) {
    }

    /**
     * Limites por IP. trustForwardedFor: só habilite atrás de um proxy confiável que sobrescreva o
     * X-Forwarded-For; caso contrário qualquer cliente poderia forjar o IP e fugir do limite.
     */
    public record RateLimit(boolean enabled, boolean trustForwardedFor, int bookingsPerHour, int cancelsPerHour,
                            int readsPerMinute, int authPerMinute) {
    }
}
