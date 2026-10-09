package com.clinicbook.service;

import com.clinicbook.domain.Appointment;
import com.clinicbook.domain.AppointmentStatus;
import com.clinicbook.domain.Client;
import com.clinicbook.domain.Professional;
import com.clinicbook.domain.ServiceOffering;
import com.clinicbook.repository.AppointmentRepository;
import com.clinicbook.web.error.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentAdminServiceTest {

    private static final Instant NOW = Instant.parse("2030-06-03T12:00:00Z");

    @Mock AppointmentRepository appointments;
    @Mock ReminderService reminders;

    private final UUID clinicId = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();
    private AppointmentAdminService service;

    @BeforeEach
    void setUp() {
        service = new AppointmentAdminService(appointments, reminders, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private Appointment appointmentAt(Instant start) {
        var a = new Appointment(clinicId, new Professional(clinicId, "Dra. Ana"),
                new ServiceOffering(clinicId, "Consulta", 30), new Client(clinicId, "João", "j@x.com", null),
                start, start.plus(30, ChronoUnit.MINUTES), "token");
        when(appointments.findByIdAndClinicId(id, clinicId)).thenReturn(Optional.of(a));
        return a;
    }

    @Test
    void cancelarConsultaFutura_cancelaLembretesPendentes() {
        Appointment a = appointmentAt(NOW.plus(2, ChronoUnit.DAYS));

        service.updateStatus(clinicId, id, AppointmentStatus.CANCELLED);

        assertThat(a.getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
        verify(reminders).cancelPending(a);
    }

    @Test
    void concluirConsultaQueAindaNaoComecou_e_conflito() {
        appointmentAt(NOW.plus(2, ChronoUnit.DAYS));

        assertThatThrownBy(() -> service.updateStatus(clinicId, id, AppointmentStatus.COMPLETED))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
        verifyNoInteractions(reminders);
    }

    @Test
    void marcarFaltaDepoisDoHorario_funciona() {
        Appointment a = appointmentAt(NOW.minus(1, ChronoUnit.HOURS));

        service.updateStatus(clinicId, id, AppointmentStatus.NO_SHOW);

        assertThat(a.getStatus()).isEqualTo(AppointmentStatus.NO_SHOW);
    }

    @Test
    void estadosFinaisNaoVoltamParaAgendada() {
        Appointment a = appointmentAt(NOW.minus(1, ChronoUnit.HOURS));
        a.setStatus(AppointmentStatus.COMPLETED);

        assertThatThrownBy(() -> service.updateStatus(clinicId, id, AppointmentStatus.SCHEDULED))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.updateStatus(clinicId, id, AppointmentStatus.NO_SHOW))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void consultaDeOutraClinica_e_404() {
        when(appointments.findByIdAndClinicId(id, clinicId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateStatus(clinicId, id, AppointmentStatus.CANCELLED))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }
}
