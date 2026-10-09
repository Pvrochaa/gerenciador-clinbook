package com.clinicbook.web;

import com.clinicbook.security.AuthUser;
import com.clinicbook.service.CatalogService;
import com.clinicbook.web.dto.CatalogDtos.ProfessionalRequest;
import com.clinicbook.web.dto.CatalogDtos.ProfessionalResponse;
import com.clinicbook.web.dto.CatalogDtos.WorkingHoursRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/professionals")
@Tag(name = "Painel: profissionais")
public class ProfessionalController {

    private final CatalogService catalog;

    public ProfessionalController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<ProfessionalResponse> list(@AuthenticationPrincipal AuthUser user) {
        return catalog.listProfessionals(user.clinicId());
    }

    @GetMapping("/{id}")
    public ProfessionalResponse get(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return catalog.getProfessional(user.clinicId(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProfessionalResponse create(@AuthenticationPrincipal AuthUser user,
                                       @Valid @RequestBody ProfessionalRequest req) {
        return catalog.createProfessional(user.clinicId(), req);
    }

    @PutMapping("/{id}")
    public ProfessionalResponse update(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                       @Valid @RequestBody ProfessionalRequest req) {
        return catalog.updateProfessional(user.clinicId(), id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        catalog.deleteProfessional(user.clinicId(), id);
    }

    @PutMapping("/{id}/working-hours")
    public ProfessionalResponse replaceWorkingHours(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                                    @Valid @RequestBody WorkingHoursRequest req) {
        return catalog.replaceWorkingHours(user.clinicId(), id, req);
    }
}
