package com.clinicbook.service;

import com.clinicbook.domain.AppUser;
import com.clinicbook.domain.Clinic;
import com.clinicbook.domain.Role;
import com.clinicbook.repository.ClinicRepository;
import com.clinicbook.repository.UserRepository;
import com.clinicbook.security.AuthUser;
import com.clinicbook.security.JwtService;
import com.clinicbook.web.dto.AuthDtos.AuthResponse;
import com.clinicbook.web.dto.AuthDtos.LoginRequest;
import com.clinicbook.web.dto.AuthDtos.RegisterClinicRequest;
import com.clinicbook.web.error.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Locale;

@Service
public class AuthService {

    private final ClinicRepository clinics;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    /** Hash descartável: mantém o tempo de resposta parecido quando o e-mail não existe. */
    private final String dummyHash;

    public AuthService(ClinicRepository clinics, UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.clinics = clinics;
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public AuthResponse registerClinic(RegisterClinicRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        String zone = validateZone(req.timezone());
        if (clinics.existsBySlug(req.slug())) {
            throw ApiException.conflict("Este endereço (slug) já está em uso");
        }
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("E-mail já cadastrado");
        }
        try {
            Clinic clinic = clinics.saveAndFlush(new Clinic(req.clinicName().trim(), req.slug(), zone));
            AppUser owner = users.saveAndFlush(
                    new AppUser(clinic.getId(), email, encoder.encode(req.password()), Role.OWNER));
            return tokenFor(owner);
        } catch (DataIntegrityViolationException e) { // corrida entre dois cadastros simultâneos
            throw ApiException.conflict("Slug ou e-mail já cadastrado");
        }
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        AppUser user = users.findByEmail(req.email().trim().toLowerCase(Locale.ROOT)).orElse(null);
        boolean ok = encoder.matches(req.password(), user != null ? user.getPasswordHash() : dummyHash);
        if (user == null || !ok) {
            throw ApiException.unauthorized("E-mail ou senha inválidos");
        }
        return tokenFor(user);
    }

    private AuthResponse tokenFor(AppUser user) {
        String token = jwt.generate(new AuthUser(user.getId(), user.getClinicId(), user.getRole()));
        return new AuthResponse(token, "Bearer", jwt.ttlSeconds(), user.getClinicId(), user.getRole());
    }

    private static String validateZone(String tz) {
        try {
            return ZoneId.of(tz).getId();
        } catch (DateTimeException e) {
            throw ApiException.badRequest("Fuso horário inválido: " + tz);
        }
    }
}
