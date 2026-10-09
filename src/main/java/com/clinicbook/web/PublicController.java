package com.clinicbook.web;

import com.clinicbook.service.BookingService;
import com.clinicbook.web.dto.AppointmentDtos.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/public")
@Tag(name = "Público: agendamento")
@SecurityRequirements // sem autenticação
public class PublicController {

    private final BookingService booking;

    public PublicController(BookingService booking) {
        this.booking = booking;
    }

    @GetMapping("/{slug}")
    public PublicClinicResponse clinic(@PathVariable String slug) {
        return booking.clinicInfo(slug);
    }

    @GetMapping("/{slug}/services")
    public List<PublicServiceResponse> services(@PathVariable String slug) {
        return booking.listServices(slug);
    }

    @GetMapping("/{slug}/professionals")
    public List<PublicProfessionalResponse> professionals(@PathVariable String slug) {
        return booking.listProfessionals(slug);
    }

    @GetMapping("/{slug}/availability")
    public AvailabilityResponse availability(@PathVariable String slug, @RequestParam UUID serviceId,
                                             @RequestParam UUID professionalId,
                                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return booking.availability(slug, serviceId, professionalId, date);
    }

    @PostMapping("/{slug}/appointments")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse book(@PathVariable String slug, @Valid @RequestBody BookingRequest req) {
        return booking.book(slug, req);
    }

    @DeleteMapping("/appointments/{cancelToken}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable String cancelToken) {
        booking.cancelByToken(cancelToken);
    }
}
