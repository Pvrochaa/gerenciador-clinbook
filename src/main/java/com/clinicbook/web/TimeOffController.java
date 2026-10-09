package com.clinicbook.web;

import com.clinicbook.security.AuthUser;
import com.clinicbook.service.TimeOffService;
import com.clinicbook.web.dto.TimeOffDtos.TimeOffRequest;
import com.clinicbook.web.dto.TimeOffDtos.TimeOffResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Folgas e bloqueios de agenda. Dono e atendente podem gerenciar. */
@RestController
@RequestMapping("/api/time-off")
@Tag(name = "Painel: folgas e bloqueios")
public class TimeOffController {

    private final TimeOffService timeOff;

    public TimeOffController(TimeOffService timeOff) {
        this.timeOff = timeOff;
    }

    @GetMapping
    public List<TimeOffResponse> list(@AuthenticationPrincipal AuthUser user,
                                      @RequestParam(required = false) UUID professionalId,
                                      @RequestParam Instant from, @RequestParam Instant to) {
        return timeOff.list(user.clinicId(), professionalId, from, to);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TimeOffResponse create(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody TimeOffRequest req) {
        return timeOff.create(user.clinicId(), req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        timeOff.delete(user.clinicId(), id);
    }
}
