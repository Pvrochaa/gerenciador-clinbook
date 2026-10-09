package com.clinicbook.web;

import com.clinicbook.security.AuthUser;
import com.clinicbook.service.UserService;
import com.clinicbook.web.dto.UserDtos.CreateAttendantRequest;
import com.clinicbook.web.dto.UserDtos.UserResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Apenas o dono (ver SecurityConfig). */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Painel: usuários (dono)")
public class UserController {

    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping
    public List<UserResponse> list(@AuthenticationPrincipal AuthUser user) {
        return users.list(user.clinicId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse createAttendant(@AuthenticationPrincipal AuthUser user,
                                        @Valid @RequestBody CreateAttendantRequest req) {
        return users.createAttendant(user.clinicId(), req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        users.deleteAttendant(user.clinicId(), id);
    }
}
