package com.clinicbook.web;

import com.clinicbook.service.AuthService;
import com.clinicbook.web.dto.AuthDtos.AuthResponse;
import com.clinicbook.web.dto.AuthDtos.LoginRequest;
import com.clinicbook.web.dto.AuthDtos.RegisterClinicRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticação")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register-clinic")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse registerClinic(@Valid @RequestBody RegisterClinicRequest req) {
        return auth.registerClinic(req);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req);
    }
}
