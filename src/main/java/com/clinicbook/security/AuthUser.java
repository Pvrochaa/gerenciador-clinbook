package com.clinicbook.security;

import com.clinicbook.domain.Role;

import java.util.UUID;

/** Principal autenticado extraído do JWT. */
public record AuthUser(UUID userId, UUID clinicId, Role role) {
}
