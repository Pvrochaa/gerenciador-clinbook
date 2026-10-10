package com.clinicbook.web;

import com.clinicbook.repository.ClinicRepository;
import com.clinicbook.security.AuthUser;
import com.clinicbook.web.error.ApiException;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/clinic")
@Tag(name = "Painel: clínica")
public class ClinicController {

    public record ClinicResponse(String name, String slug, String timezone) {
    }

    private final ClinicRepository clinics;

    public ClinicController(ClinicRepository clinics) {
        this.clinics = clinics;
    }

    /** Dados da clínica do usuário logado. O painel usa o fuso para exibir os horários (a API devolve UTC). */
    @GetMapping
    public ClinicResponse current(@AuthenticationPrincipal AuthUser user) {
        return clinics.findById(user.clinicId())
                .map(c -> new ClinicResponse(c.getName(), c.getSlug(), c.getTimezone()))
                .orElseThrow(() -> ApiException.notFound("Clínica não encontrada"));
    }
}
