package com.clinicbook.repository;

import com.clinicbook.domain.ServiceOffering;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceRepository extends JpaRepository<ServiceOffering, UUID> {

    List<ServiceOffering> findByClinicIdAndActiveTrueOrderByName(UUID clinicId);

    Optional<ServiceOffering> findByIdAndClinicId(UUID id, UUID clinicId);

    Optional<ServiceOffering> findByIdAndClinicIdAndActiveTrue(UUID id, UUID clinicId);
}
