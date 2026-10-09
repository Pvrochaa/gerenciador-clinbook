package com.clinicbook.service;

import com.clinicbook.domain.Appointment;
import com.clinicbook.domain.Reminder;
import com.clinicbook.domain.ReminderStatus;
import com.clinicbook.domain.ReminderType;
import com.clinicbook.repository.ReminderRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
public class ReminderService {

    private static final Duration REMINDER_LEAD = Duration.ofHours(24);

    private final ReminderRepository reminders;
    private final Clock clock;

    public ReminderService(ReminderRepository reminders, Clock clock) {
        this.reminders = reminders;
        this.clock = clock;
    }

    /** Confirmação imediata + lembrete 24h antes (se ainda houver tempo). Deve rodar na transação do agendamento. */
    public void scheduleFor(Appointment appointment) {
        Instant now = clock.instant();
        reminders.save(new Reminder(appointment.getClinicId(), appointment, now, ReminderType.CONFIRMATION));
        Instant reminderAt = appointment.getStartAt().minus(REMINDER_LEAD);
        if (reminderAt.isAfter(now)) {
            reminders.save(new Reminder(appointment.getClinicId(), appointment, reminderAt, ReminderType.REMINDER_24H));
        }
    }

    /** Cancela envios pendentes (ex.: consulta cancelada). */
    public void cancelPending(Appointment appointment) {
        reminders.updateStatusByAppointment(appointment.getId(), ReminderStatus.PENDING, ReminderStatus.CANCELLED);
    }
}
