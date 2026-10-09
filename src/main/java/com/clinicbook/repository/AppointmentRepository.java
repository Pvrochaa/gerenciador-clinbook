package com.clinicbook.repository;

import com.clinicbook.domain.Appointment;
import com.clinicbook.domain.AppointmentStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID> {

    @Query("""
            select a from Appointment a
            where a.professional.id = :professionalId and a.status = :status
              and a.startAt < :to and a.endAt > :from
            """)
    List<Appointment> findOverlapping(@Param("professionalId") UUID professionalId,
                                      @Param("status") AppointmentStatus status,
                                      @Param("from") Instant from, @Param("to") Instant to);

    long countByClientIdAndStatusAndStartAtAfter(UUID clientId, AppointmentStatus status, Instant after);

    @EntityGraph(attributePaths = {"professional", "service", "client"})
    @Query("""
            select a from Appointment a
            where a.clinicId = :clinicId and a.startAt >= :from and a.startAt < :to
            order by a.startAt
            """)
    List<Appointment> findInRange(@Param("clinicId") UUID clinicId,
                                  @Param("from") Instant from, @Param("to") Instant to);

    @EntityGraph(attributePaths = {"professional", "service", "client"})
    Optional<Appointment> findByIdAndClinicId(UUID id, UUID clinicId);

    @EntityGraph(attributePaths = {"professional", "service", "client"})
    Optional<Appointment> findByCancelToken(String cancelToken);
}
