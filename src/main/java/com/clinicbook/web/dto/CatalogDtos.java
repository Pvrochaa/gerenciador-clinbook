package com.clinicbook.web.dto;

import com.clinicbook.domain.Professional;
import com.clinicbook.domain.ServiceOffering;
import com.clinicbook.domain.WorkingHour;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record ServiceRequest(
            @NotBlank @Size(max = 120) String name,
            @NotNull @Min(5) @Max(480) Integer durationMinutes) {
    }

    public record ServiceResponse(UUID id, String name, int durationMinutes) {
        public static ServiceResponse of(ServiceOffering s) {
            return new ServiceResponse(s.getId(), s.getName(), s.getDurationMinutes());
        }
    }

    public record ProfessionalRequest(@NotBlank @Size(max = 120) String name) {
    }

    public record WorkingHourDto(
            @NotNull @Min(1) @Max(7) Integer dayOfWeek,
            @NotNull LocalTime startTime,
            @NotNull LocalTime endTime) {
        public static WorkingHourDto of(WorkingHour w) {
            return new WorkingHourDto(w.getDayOfWeek(), w.getStartTime(), w.getEndTime());
        }
    }

    public record WorkingHoursRequest(@NotNull @Size(max = 50) List<@Valid @NotNull WorkingHourDto> hours) {
    }

    public record ProfessionalResponse(UUID id, String name, List<WorkingHourDto> workingHours) {
        public static ProfessionalResponse of(Professional p, List<WorkingHour> hours) {
            return new ProfessionalResponse(p.getId(), p.getName(), hours.stream().map(WorkingHourDto::of).toList());
        }
    }
}
