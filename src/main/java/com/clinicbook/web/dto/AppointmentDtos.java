package com.clinicbook.web.dto;

import com.clinicbook.domain.Appointment;
import com.clinicbook.domain.AppointmentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class AppointmentDtos {

    private AppointmentDtos() {
    }

    // ---- painel da clínica ----

    public record StatusRequest(@NotNull AppointmentStatus status) {
    }

    public record AppointmentResponse(UUID id, UUID professionalId, String professionalName, UUID serviceId,
                                      String serviceName, String clientName, String clientEmail, String clientPhone,
                                      Instant startAt, Instant endAt, AppointmentStatus status) {
        public static AppointmentResponse of(Appointment a) {
            return new AppointmentResponse(a.getId(), a.getProfessional().getId(), a.getProfessional().getName(),
                    a.getService().getId(), a.getService().getName(), a.getClient().getName(),
                    a.getClient().getEmail(), a.getClient().getPhone(), a.getStartAt(), a.getEndAt(), a.getStatus());
        }
    }

    // ---- página pública ----

    public record PublicClinicResponse(String name, String slug, String timezone) {
    }

    public record PublicServiceResponse(UUID id, String name, int durationMinutes) {
    }

    public record PublicProfessionalResponse(UUID id, String name) {
    }

    public record Slot(Instant startsAt, Instant endsAt, String localTime) {
    }

    public record AvailabilityResponse(LocalDate date, String timezone, List<Slot> slots) {
    }

    public record ClientDto(
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 30) String phone) {
    }

    public record BookingRequest(
            @NotNull UUID serviceId,
            @NotNull UUID professionalId,
            @NotNull Instant startsAt,
            @NotNull @Valid ClientDto client) {
    }

    public record BookingResponse(UUID id, String serviceName, String professionalName, Instant startsAt,
                                  Instant endsAt, String timezone, AppointmentStatus status, String cancelToken,
                                  String cancelUrl) {
    }
}
