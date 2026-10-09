package com.clinicbook.web;

import com.clinicbook.security.AuthUser;
import com.clinicbook.service.CatalogService;
import com.clinicbook.web.dto.CatalogDtos.ServiceRequest;
import com.clinicbook.web.dto.CatalogDtos.ServiceResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/services")
@Tag(name = "Painel: serviços")
public class ServiceController {

    private final CatalogService catalog;

    public ServiceController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<ServiceResponse> list(@AuthenticationPrincipal AuthUser user) {
        return catalog.listServices(user.clinicId());
    }

    @GetMapping("/{id}")
    public ServiceResponse get(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return catalog.getService(user.clinicId(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceResponse create(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody ServiceRequest req) {
        return catalog.createService(user.clinicId(), req);
    }

    @PutMapping("/{id}")
    public ServiceResponse update(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                  @Valid @RequestBody ServiceRequest req) {
        return catalog.updateService(user.clinicId(), id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        catalog.deleteService(user.clinicId(), id);
    }
}
