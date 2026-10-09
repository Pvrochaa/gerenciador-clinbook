package com.clinicbook.web.dto;

import com.clinicbook.domain.TimeOff;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class TimeOffDtos {

    private TimeOffDtos() {
    }

    public record TimeOffRequest(
            @NotNull UUID professionalId,
            @NotNull Instant startAt,
            @NotNull Instant endAt,
            @Size(max = 200) String reason) {
    }

    /** conflictingAppointments: consultas já agendadas dentro da folga (não são canceladas automaticamente). */
    public record TimeOffResponse(UUID id, UUID professionalId, Instant startAt, Instant endAt, String reason,
                                  long conflictingAppointments) {
        public static TimeOffResponse of(TimeOff t, long conflicts) {
            return new TimeOffResponse(t.getId(), t.getProfessionalId(), t.getStartAt(), t.getEndAt(), t.getReason(),
                    conflicts);
        }
    }
}
