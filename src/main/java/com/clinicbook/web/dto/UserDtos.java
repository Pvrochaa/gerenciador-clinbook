package com.clinicbook.web.dto;

import com.clinicbook.domain.AppUser;
import com.clinicbook.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class UserDtos {

    private UserDtos() {
    }

    public record CreateAttendantRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72, message = "a senha precisa ter entre 8 e 72 caracteres") String password) {
    }

    public record UserResponse(UUID id, String email, Role role) {
        public static UserResponse of(AppUser u) {
            return new UserResponse(u.getId(), u.getEmail(), u.getRole());
        }
    }
}
