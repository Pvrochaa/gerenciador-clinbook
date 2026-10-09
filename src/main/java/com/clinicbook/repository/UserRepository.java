package com.clinicbook.repository;

import com.clinicbook.domain.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByEmail(String email);

    boolean existsByEmail(String email);

    java.util.List<AppUser> findByClinicIdOrderByEmail(UUID clinicId);

    Optional<AppUser> findByIdAndClinicId(UUID id, UUID clinicId);
}
