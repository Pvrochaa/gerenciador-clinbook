package com.clinicbook.web;

import com.clinicbook.security.AuthUser;
import com.clinicbook.service.AppointmentAdminService;
import com.clinicbook.web.dto.AppointmentDtos.AppointmentResponse;
import com.clinicbook.web.dto.AppointmentDtos.StatusRequest;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/appointments")
@Tag(name = "Painel: consultas")
public class AppointmentController {

    private final AppointmentAdminService appointments;

    public AppointmentController(AppointmentAdminService appointments) {
        this.appointments = appointments;
    }

    @GetMapping
    public List<AppointmentResponse> list(
            @AuthenticationPrincipal AuthUser user,
            @Parameter(description = "Início (UTC, ISO-8601), inclusivo") @RequestParam Instant from,
            @Parameter(description = "Fim (UTC, ISO-8601), exclusivo; máx. 93 dias após 'from'") @RequestParam Instant to) {
        return appointments.list(user.clinicId(), from, to);
    }

    @PatchMapping("/{id}/status")
    public AppointmentResponse updateStatus(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                            @Valid @RequestBody StatusRequest req) {
        return appointments.updateStatus(user.clinicId(), id, req.status());
    }
}
