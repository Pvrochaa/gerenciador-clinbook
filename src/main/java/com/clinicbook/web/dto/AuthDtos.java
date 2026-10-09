package com.clinicbook.web.dto;

import com.clinicbook.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterClinicRequest(
            @NotBlank @Size(max = 120) String clinicName,
            @NotBlank @Size(min = 3, max = 60)
            @Pattern(regexp = "[a-z0-9]+(-[a-z0-9]+)*", message = "use letras minúsculas, números e hífens") String slug,
            @NotBlank String timezone,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72, message = "a senha precisa ter entre 8 e 72 caracteres") String password) {
    }

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {
    }

    public record AuthResponse(String token, String tokenType, long expiresInSeconds, UUID clinicId, Role role) {
    }
}
