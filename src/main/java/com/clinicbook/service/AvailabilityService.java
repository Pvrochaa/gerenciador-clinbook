package com.clinicbook.service;

import com.clinicbook.config.AppProperties;
import com.clinicbook.domain.AppointmentStatus;
import com.clinicbook.domain.Clinic;
import com.clinicbook.domain.Appointment;
import com.clinicbook.domain.TimeOff;
import com.clinicbook.domain.WorkingHour;
import com.clinicbook.repository.AppointmentRepository;
import com.clinicbook.repository.TimeOffRepository;
import com.clinicbook.repository.WorkingHourRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Calcula horários livres: janelas de trabalho do dia (hora local da clínica), menos consultas agendadas e folgas,
 * em passos de {@code slotStepMinutes}, respeitando a antecedência mínima.
 */
@Service
public class AvailabilityService {

    private final WorkingHourRepository workingHours;
    private final AppointmentRepository appointments;
    private final TimeOffRepository timeOffs;
    private final AppProperties props;
    private final Clock clock;

    public AvailabilityService(WorkingHourRepository workingHours, AppointmentRepository appointments,
                               TimeOffRepository timeOffs, AppProperties props, Clock clock) {
        this.workingHours = workingHours;
        this.appointments = appointments;
        this.timeOffs = timeOffs;
        this.props = props;
        this.clock = clock;
    }

    /** Inícios possíveis (UTC, em ordem crescente) para um serviço de {@code durationMinutes} nesse dia local. */
    public List<Instant> freeSlots(Clinic clinic, UUID professionalId, int durationMinutes, LocalDate date) {
        ZoneId zone = clinic.getZone();
        Duration duration = Duration.ofMinutes(durationMinutes);
        Duration step = Duration.ofMinutes(props.booking().slotStepMinutes());
        Instant earliest = clock.instant().plus(Duration.ofMinutes(props.booking().minNoticeMinutes()));

        Instant dayStart = date.atStartOfDay(zone).toInstant();
        Instant dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant();

        List<WorkingHour> windows = workingHours.findByProfessionalIdAndDayOfWeek(professionalId,
                date.getDayOfWeek().getValue());
        if (windows.isEmpty()) {
            return List.of();
        }
        List<Appointment> booked = appointments.findOverlapping(professionalId, AppointmentStatus.SCHEDULED,
                dayStart, dayEnd);
        List<TimeOff> blocks = timeOffs.findOverlapping(professionalId, dayStart, dayEnd);

        // TreeSet-like dedupe: janelas sobrepostas não geram o mesmo horário duas vezes
        List<Instant> result = new ArrayList<>();
        for (WorkingHour w : windows.stream().sorted((a, b) -> a.getStartTime().compareTo(b.getStartTime())).toList()) {
            ZonedDateTime cursor = ZonedDateTime.of(date, w.getStartTime(), zone);
            Instant windowEnd = ZonedDateTime.of(date, w.getEndTime(), zone).toInstant();
            while (!cursor.toInstant().plus(duration).isAfter(windowEnd)) {
                Instant start = cursor.toInstant();
                Instant end = start.plus(duration);
                if (!start.isBefore(earliest) && !overlapsAny(start, end, booked, blocks) && !result.contains(start)) {
                    result.add(start);
                }
                cursor = cursor.plus(step);
            }
        }
        result.sort(null);
        return result;
    }

    private static boolean overlapsAny(Instant start, Instant end, List<Appointment> booked, List<TimeOff> blocks) {
        for (Appointment a : booked) {
            if (a.getStartAt().isBefore(end) && a.getEndAt().isAfter(start)) {
                return true;
            }
        }
        for (TimeOff t : blocks) {
            if (t.getStartAt().isBefore(end) && t.getEndAt().isAfter(start)) {
                return true;
            }
        }
        return false;
    }
}
