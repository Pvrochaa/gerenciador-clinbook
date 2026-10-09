package com.clinicbook.service;

import com.clinicbook.config.AppProperties;
import com.clinicbook.domain.Appointment;
import com.clinicbook.domain.AppointmentStatus;
import com.clinicbook.domain.Clinic;
import com.clinicbook.domain.TimeOff;
import com.clinicbook.domain.WorkingHour;
import com.clinicbook.repository.AppointmentRepository;
import com.clinicbook.repository.TimeOffRepository;
import com.clinicbook.repository.WorkingHourRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AvailabilityServiceTest {

    private static final ZoneId SP = ZoneId.of("America/Sao_Paulo"); // UTC-3, sem horário de verão desde 2019
    private static final LocalDate TUESDAY = LocalDate.of(2030, 6, 4);

    @Mock WorkingHourRepository workingHours;
    @Mock AppointmentRepository appointments;
    @Mock TimeOffRepository timeOffs;

    private final UUID professionalId = UUID.randomUUID();
    private final Clinic clinic = new Clinic("Clínica", "clinica", "America/Sao_Paulo");
    private AvailabilityService service;

    @BeforeEach
    void setUp() {
        // "agora" = segunda 2030-06-03 12:00 UTC, bem antes do dia testado
        Clock clock = Clock.fixed(Instant.parse("2030-06-03T12:00:00Z"), ZoneOffset.UTC);
        var props = new AppProperties("http://localhost", new AppProperties.Jwt("x".repeat(32), 60),
                new AppProperties.Booking(15, 60, 180, 3), new AppProperties.Mail("a@b.c"),
                new AppProperties.Reminders(false, 1000, 10, 3), null);
        service = new AvailabilityService(workingHours, appointments, timeOffs, props, clock);
    }

    private static Instant local(LocalDate d, String time) {
        return ZonedDateTime.of(d, LocalTime.parse(time), SP).toInstant();
    }

    private void workingWindow(String start, String end) {
        when(workingHours.findByProfessionalIdAndDayOfWeek(professionalId, 2))
                .thenReturn(List.of(new WorkingHour(clinic.getId(), professionalId, 2,
                        LocalTime.parse(start), LocalTime.parse(end))));
    }

    @Test
    void geraSlotsEmPassosDeQuinzeMinutosDentroDaJanela() {
        workingWindow("09:00", "11:00");
        when(appointments.findOverlapping(eq(professionalId), eq(AppointmentStatus.SCHEDULED), any(), any()))
                .thenReturn(List.of());
        when(timeOffs.findOverlapping(eq(professionalId), any(), any())).thenReturn(List.of());

        List<Instant> slots = service.freeSlots(clinic, professionalId, 60, TUESDAY);

        // início de 09:00 a 10:00 (um serviço de 60 min precisa terminar até 11:00)
        assertThat(slots).containsExactly(local(TUESDAY, "09:00"), local(TUESDAY, "09:15"),
                local(TUESDAY, "09:30"), local(TUESDAY, "09:45"), local(TUESDAY, "10:00"));
    }

    @Test
    void naoOferecaHorariosQueSobrepoemConsultaAgendada() {
        workingWindow("09:00", "12:00");
        var existing = new Appointment(clinic.getId(), null, null, null,
                local(TUESDAY, "10:00"), local(TUESDAY, "11:00"), "t");
        when(appointments.findOverlapping(eq(professionalId), eq(AppointmentStatus.SCHEDULED), any(), any()))
                .thenReturn(List.of(existing));
        when(timeOffs.findOverlapping(eq(professionalId), any(), any())).thenReturn(List.of());

        List<Instant> slots = service.freeSlots(clinic, professionalId, 60, TUESDAY);

        // 09:00 termina exatamente às 10:00 (permitido); 09:15..10:45 colidem; 11:00 começa quando a outra termina
        assertThat(slots).containsExactly(local(TUESDAY, "09:00"), local(TUESDAY, "11:00"));
    }

    @Test
    void respeitaFolgas() {
        workingWindow("09:00", "11:00");
        when(appointments.findOverlapping(eq(professionalId), eq(AppointmentStatus.SCHEDULED), any(), any()))
                .thenReturn(List.of());
        when(timeOffs.findOverlapping(eq(professionalId), any(), any())).thenReturn(List.of(
                new TimeOff(clinic.getId(), professionalId, local(TUESDAY, "09:00"), local(TUESDAY, "10:00"), "x")));

        List<Instant> slots = service.freeSlots(clinic, professionalId, 30, TUESDAY);

        assertThat(slots.get(0)).isEqualTo(local(TUESDAY, "10:00"));
        assertThat(slots).hasSize(3); // 10:00, 10:15, 10:30
    }

    @Test
    void diaSemExpedienteNaoTemSlots() {
        when(workingHours.findByProfessionalIdAndDayOfWeek(professionalId, 2)).thenReturn(List.of());

        assertThat(service.freeSlots(clinic, professionalId, 30, TUESDAY)).isEmpty();
    }

    @Test
    void respeitaAntecedenciaMinima() {
        // agora = 12:00Z = 09:00 em São Paulo; antecedência de 60 min => primeiro horário possível é 10:00
        LocalDate today = LocalDate.of(2030, 6, 3);
        when(workingHours.findByProfessionalIdAndDayOfWeek(professionalId, 1))
                .thenReturn(List.of(new WorkingHour(clinic.getId(), professionalId, 1,
                        LocalTime.parse("08:00"), LocalTime.parse("11:00"))));
        when(appointments.findOverlapping(eq(professionalId), eq(AppointmentStatus.SCHEDULED), any(), any()))
                .thenReturn(List.of());
        when(timeOffs.findOverlapping(eq(professionalId), any(), any())).thenReturn(List.of());

        List<Instant> slots = service.freeSlots(clinic, professionalId, 60, today);

        assertThat(slots).containsExactly(local(today, "10:00"));
    }
}
