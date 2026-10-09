package com.clinicbook.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class ReminderScheduler {

    private final ReminderDispatcher dispatcher;

    public ReminderScheduler(ReminderDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    @Scheduled(fixedDelayString = "${app.reminders.poll-interval-ms:30000}", initialDelay = 10_000)
    public void run() {
        dispatcher.dispatchDue();
    }
}
