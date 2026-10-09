package com.clinicbook.service;

import com.clinicbook.domain.AppointmentStatus;
import com.clinicbook.domain.TimeOff;
import com.clinicbook.repository.AppointmentRepository;
import com.clinicbook.repository.ProfessionalRepository;
import com.clinicbook.repository.TimeOffRepository;
import com.clinicbook.web.dto.TimeOffDtos.TimeOffRequest;
import com.clinicbook.web.dto.TimeOffDtos.TimeOffResponse;
import com.clinicbook.web.error.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class TimeOffService {

    private static final Duration MAX_RANGE = Duration.ofDays(366);

    private final TimeOffRepository timeOffs;
    private final ProfessionalRepository professionals;
    private final AppointmentRepository appointments;

    public TimeOffService(TimeOffRepository timeOffs, ProfessionalRepository professionals,
                          AppointmentRepository appointments) {
        this.timeOffs = timeOffs;
        this.professionals = professionals;
        this.appointments = appointments;
    }

    @Transactional(readOnly = true)
    public List<TimeOffResponse> list(UUID clinicId, UUID professionalId, Instant from, Instant to) {
        if (!to.isAfter(from) || Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw ApiException.badRequest("Intervalo inválido (máximo de 366 dias)");
        }
        List<TimeOff> found = professionalId == null
                ? timeOffs.findByClinicInRange(clinicId, from, to)
                : timeOffs.findByProfessionalInRange(clinicId, professionalId, from, to);
        return found.stream().map(t -> TimeOffResponse.of(t, conflicts(t))).toList();
    }

    @Transactional
    public TimeOffResponse create(UUID clinicId, TimeOffRequest req) {
        if (!req.endAt().isAfter(req.startAt())) {
            throw ApiException.badRequest("O fim deve ser depois do início");
        }
        professionals.findByIdAndClinicIdAndActiveTrue(req.professionalId(), clinicId)
                .orElseThrow(() -> ApiException.notFound("Profissional não encontrado"));
        TimeOff t = timeOffs.save(new TimeOff(clinicId, req.professionalId(), req.startAt(), req.endAt(),
                req.reason() == null || req.reason().isBlank() ? null : req.reason().trim()));
        return TimeOffResponse.of(t, conflicts(t));
    }

    @Transactional
    public void delete(UUID clinicId, UUID id) {
        timeOffs.delete(timeOffs.findByIdAndClinicId(id, clinicId)
                .orElseThrow(() -> ApiException.notFound("Folga não encontrada")));
    }

    private long conflicts(TimeOff t) {
        return appointments.findOverlapping(t.getProfessionalId(), AppointmentStatus.SCHEDULED,
                t.getStartAt(), t.getEndAt()).size();
    }
}
