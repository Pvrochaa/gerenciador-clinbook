package com.clinicbook.service;

import com.clinicbook.domain.AppUser;
import com.clinicbook.domain.Role;
import com.clinicbook.repository.UserRepository;
import com.clinicbook.web.dto.UserDtos.CreateAttendantRequest;
import com.clinicbook.web.dto.UserDtos.UserResponse;
import com.clinicbook.web.error.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Gestão de usuários da clínica pelo dono. Só atendentes são criados/removidos aqui; o dono nasce no cadastro. */
@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;

    public UserService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list(UUID clinicId) {
        return users.findByClinicIdOrderByEmail(clinicId).stream().map(UserResponse::of).toList();
    }

    @Transactional
    public UserResponse createAttendant(UUID clinicId, CreateAttendantRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("E-mail já cadastrado");
        }
        try {
            return UserResponse.of(users.saveAndFlush(
                    new AppUser(clinicId, email, encoder.encode(req.password()), Role.ATTENDANT)));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("E-mail já cadastrado");
        }
    }

    @Transactional
    public void deleteAttendant(UUID clinicId, UUID id) {
        AppUser u = users.findByIdAndClinicId(id, clinicId)
                .orElseThrow(() -> ApiException.notFound("Usuário não encontrado"));
        if (u.getRole() != Role.ATTENDANT) {
            throw ApiException.conflict("Só é possível remover atendentes");
        }
        users.delete(u);
    }
}
