package com.clinicbook.repository;

import com.clinicbook.domain.Professional;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProfessionalRepository extends JpaRepository<Professional, UUID> {

    List<Professional> findByClinicIdAndActiveTrueOrderByName(UUID clinicId);

    Optional<Professional> findByIdAndClinicId(UUID id, UUID clinicId);

    Optional<Professional> findByIdAndClinicIdAndActiveTrue(UUID id, UUID clinicId);
}
