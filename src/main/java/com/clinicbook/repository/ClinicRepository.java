package com.clinicbook.repository;

import com.clinicbook.domain.Clinic;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ClinicRepository extends JpaRepository<Clinic, UUID> {

    Optional<Clinic> findBySlug(String slug);

    boolean existsBySlug(String slug);
}
