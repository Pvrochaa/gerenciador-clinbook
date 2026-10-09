package com.clinicbook.service;

import com.clinicbook.config.AppProperties;
import com.clinicbook.domain.Appointment;
import com.clinicbook.domain.AppointmentStatus;
import com.clinicbook.domain.Clinic;
import com.clinicbook.domain.Reminder;
import com.clinicbook.repository.ClinicRepository;
import com.clinicbook.repository.ReminderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Envia lembretes vencidos. Cada lote é travado com FOR UPDATE SKIP LOCKED, então várias instâncias podem rodar
 * em paralelo sem duplicar e-mails. Falhas reagendam com backoff até {@code max-attempts}.
 */
@Service
public class ReminderDispatcher {

    private static final Logger log = LoggerFactory.getLogger(ReminderDispatcher.class);

    private final ReminderRepository reminders;
    private final ClinicRepository clinics;
    private final EmailService email;
    private final AppProperties props;
    private final Clock clock;
    private final TransactionTemplate tx;

    public ReminderDispatcher(ReminderRepository reminders, ClinicRepository clinics, EmailService email,
                              AppProperties props, Clock clock, TransactionTemplate tx) {
        this.reminders = reminders;
        this.clinics = clinics;
        this.email = email;
        this.props = props;
        this.clock = clock;
        this.tx = tx;
    }

    /** @return quantos lembretes foram enviados com sucesso neste lote */
    public int dispatchDue() {
        Integer sent = tx.execute(status -> {
            Instant now = clock.instant();
            List<Reminder> due = reminders.lockDue(now, props.reminders().batchSize());
            int ok = 0;
            for (Reminder r : due) {
                Appointment a = r.getAppointment();
                if (a.getStatus() != AppointmentStatus.SCHEDULED || !a.getStartAt().isAfter(now)) {
                    r.markCancelled(); // consulta cancelada/encerrada, ou lembrete que chegou tarde demais
                    continue;
                }
                try {
                    Clinic clinic = clinics.findById(r.getClinicId()).orElseThrow();
                    email.send(r.getType(), clinic, a);
                    r.markSent(now);
                    ok++;
                } catch (Exception e) {
                    r.markFailed(now, props.reminders().maxAttempts());
                    log.warn("Falha ao enviar lembrete {} ({}), tentativa {}: {}", r.getId(), r.getType(),
                            r.getAttempts(), e.getMessage());
                }
            }
            return ok;
        });
        return sent == null ? 0 : sent;
    }
}
