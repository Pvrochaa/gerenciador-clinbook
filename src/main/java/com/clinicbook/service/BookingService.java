package com.clinicbook.service;

import com.clinicbook.config.AppProperties;
import com.clinicbook.domain.Appointment;
import com.clinicbook.domain.AppointmentStatus;
import com.clinicbook.domain.Client;
import com.clinicbook.domain.Clinic;
import com.clinicbook.domain.Professional;
import com.clinicbook.domain.ServiceOffering;
import com.clinicbook.repository.AppointmentRepository;
import com.clinicbook.repository.ClientRepository;
import com.clinicbook.repository.ClinicRepository;
import com.clinicbook.repository.ProfessionalRepository;
import com.clinicbook.repository.ServiceRepository;
import com.clinicbook.web.dto.AppointmentDtos.*;
import com.clinicbook.web.error.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Fluxo público (sem login): consulta de serviços/horários, agendamento e cancelamento por token. */
@Service
public class BookingService {

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final ClinicRepository clinics;
    private final ServiceRepository services;
    private final ProfessionalRepository professionals;
    private final ClientRepository clients;
    private final AppointmentRepository appointments;
    private final AvailabilityService availability;
    private final ReminderService reminders;
    private final AppProperties props;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public BookingService(ClinicRepository clinics, ServiceRepository services, ProfessionalRepository professionals,
                          ClientRepository clients, AppointmentRepository appointments,
                          AvailabilityService availability, ReminderService reminders, AppProperties props,
                          Clock clock) {
        this.clinics = clinics;
        this.services = services;
        this.professionals = professionals;
        this.clients = clients;
        this.appointments = appointments;
        this.availability = availability;
        this.reminders = reminders;
        this.props = props;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PublicClinicResponse clinicInfo(String slug) {
        Clinic c = clinic(slug);
        return new PublicClinicResponse(c.getName(), c.getSlug(), c.getTimezone());
    }

    @Transactional(readOnly = true)
    public List<PublicServiceResponse> listServices(String slug) {
        Clinic c = clinic(slug);
        return services.findByClinicIdAndActiveTrueOrderByName(c.getId()).stream()
                .map(s -> new PublicServiceResponse(s.getId(), s.getName(), s.getDurationMinutes())).toList();
    }

    @Transactional(readOnly = true)
    public List<PublicProfessionalResponse> listProfessionals(String slug) {
        Clinic c = clinic(slug);
        return professionals.findByClinicIdAndActiveTrueOrderByName(c.getId()).stream()
                .map(p -> new PublicProfessionalResponse(p.getId(), p.getName())).toList();
    }

    @Transactional(readOnly = true)
    public AvailabilityResponse availability(String slug, UUID serviceId, UUID professionalId, LocalDate date) {
        Clinic c = clinic(slug);
        ServiceOffering service = service(c, serviceId);
        professional(c, professionalId);
        LocalDate today = LocalDate.now(clock.withZone(c.getZone()));
        if (date.isBefore(today)) {
            return new AvailabilityResponse(date, c.getTimezone(), List.of());
        }
        if (date.isAfter(today.plusDays(props.booking().maxDaysAhead()))) {
            throw ApiException.badRequest("Só é possível consultar até " + props.booking().maxDaysAhead()
                    + " dias à frente");
        }
        ZoneId zone = c.getZone();
        Duration duration = Duration.ofMinutes(service.getDurationMinutes());
        List<Slot> slots = availability.freeSlots(c, professionalId, service.getDurationMinutes(), date).stream()
                .map(start -> new Slot(start, start.plus(duration), start.atZone(zone).format(HHMM))).toList();
        return new AvailabilityResponse(date, c.getTimezone(), slots);
    }

    @Transactional
    public BookingResponse book(String slug, BookingRequest req) {
        Clinic c = clinic(slug);
        ServiceOffering service = service(c, req.serviceId());
        Professional professional = professional(c, req.professionalId());

        Instant start = req.startsAt();
        LocalDate localDate = start.atZone(c.getZone()).toLocalDate();
        if (!availability.freeSlots(c, professional.getId(), service.getDurationMinutes(), localDate).contains(start)) {
            throw ApiException.conflict("Horário indisponível");
        }

        String email = req.client().email().trim().toLowerCase(Locale.ROOT);
        Client client = clients.findByClinicIdAndEmail(c.getId(), email)
                .orElseGet(() -> new Client(c.getId(), req.client().name().trim(), email, blankToNull(req.client().phone())));
        client.setName(req.client().name().trim());
        if (blankToNull(req.client().phone()) != null) {
            client.setPhone(req.client().phone().trim());
        }
        client = clients.save(client);

        // proteção contra "lotar a agenda": limite de consultas futuras por cliente, independente do IP
        long active = appointments.countByClientIdAndStatusAndStartAtAfter(client.getId(),
                AppointmentStatus.SCHEDULED, clock.instant());
        if (active >= props.booking().maxActivePerClient()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Limite de consultas agendadas atingido para este e-mail");
        }

        Appointment appointment = new Appointment(c.getId(), professional, service, client, start,
                start.plus(Duration.ofMinutes(service.getDurationMinutes())), newCancelToken());
        try {
            appointment = appointments.saveAndFlush(appointment);
        } catch (DataIntegrityViolationException e) {
            // a exclusion constraint do banco barrou uma reserva concorrente do mesmo horário
            throw ApiException.conflict("Horário indisponível");
        }
        reminders.scheduleFor(appointment);

        return new BookingResponse(appointment.getId(), service.getName(), professional.getName(), start,
                appointment.getEndAt(), c.getTimezone(), appointment.getStatus(), appointment.getCancelToken(),
                cancelUrl(appointment.getCancelToken()));
    }

    /** Cancelamento pelo link. Idempotente: repetir não é erro. */
    @Transactional
    public void cancelByToken(String token) {
        Appointment a = appointments.findByCancelToken(token)
                .orElseThrow(() -> ApiException.notFound("Link de cancelamento inválido"));
        if (a.getStatus() == AppointmentStatus.CANCELLED) {
            return;
        }
        if (a.getStatus() != AppointmentStatus.SCHEDULED || !a.getStartAt().isAfter(clock.instant())) {
            throw ApiException.conflict("Esta consulta não pode mais ser cancelada");
        }
        a.setStatus(AppointmentStatus.CANCELLED);
        reminders.cancelPending(a);
    }

    public String cancelUrl(String token) {
        return props.publicBaseUrl() + "/cancelar.html?token=" + token;
    }

    private String newCancelToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private Clinic clinic(String slug) {
        return clinics.findBySlug(slug).orElseThrow(() -> ApiException.notFound("Clínica não encontrada"));
    }

    private ServiceOffering service(Clinic c, UUID id) {
        return services.findByIdAndClinicIdAndActiveTrue(id, c.getId())
                .orElseThrow(() -> ApiException.notFound("Serviço não encontrado"));
    }

    private Professional professional(Clinic c, UUID id) {
        return professionals.findByIdAndClinicIdAndActiveTrue(id, c.getId())
                .orElseThrow(() -> ApiException.notFound("Profissional não encontrado"));
    }
}
