package com.clinicbook.service;

import com.clinicbook.domain.Appointment;
import com.clinicbook.domain.AppointmentStatus;
import com.clinicbook.repository.AppointmentRepository;
import com.clinicbook.web.dto.AppointmentDtos.AppointmentResponse;
import com.clinicbook.web.error.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AppointmentAdminService {

    private static final Duration MAX_RANGE = Duration.ofDays(93);

    private final AppointmentRepository appointments;
    private final ReminderService reminders;
    private final Clock clock;

    public AppointmentAdminService(AppointmentRepository appointments, ReminderService reminders, Clock clock) {
        this.appointments = appointments;
        this.reminders = reminders;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> list(UUID clinicId, Instant from, Instant to) {
        if (!to.isAfter(from)) {
            throw ApiException.badRequest("'to' deve ser depois de 'from'");
        }
        if (Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw ApiException.badRequest("O intervalo máximo é de 93 dias");
        }
        return appointments.findInRange(clinicId, from, to).stream().map(AppointmentResponse::of).toList();
    }

    /**
     * Transições permitidas: SCHEDULED -> CANCELLED | COMPLETED | NO_SHOW. Os demais estados são finais.
     * COMPLETED e NO_SHOW só fazem sentido depois do início da consulta.
     */
    @Transactional
    public AppointmentResponse updateStatus(UUID clinicId, UUID id, AppointmentStatus target) {
        Appointment a = appointments.findByIdAndClinicId(id, clinicId)
                .orElseThrow(() -> ApiException.notFound("Consulta não encontrada"));
        if (a.getStatus() == target) {
            return AppointmentResponse.of(a);
        }
        if (a.getStatus() != AppointmentStatus.SCHEDULED || target == AppointmentStatus.SCHEDULED) {
            throw ApiException.conflict("Transição inválida: " + a.getStatus() + " -> " + target);
        }
        if (target != AppointmentStatus.CANCELLED && a.getStartAt().isAfter(clock.instant())) {
            throw ApiException.conflict("A consulta ainda não começou");
        }
        a.setStatus(target);
        reminders.cancelPending(a);
        return AppointmentResponse.of(a);
    }
}
