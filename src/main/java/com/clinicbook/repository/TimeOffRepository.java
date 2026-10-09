package com.clinicbook.repository;

import com.clinicbook.domain.TimeOff;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface TimeOffRepository extends JpaRepository<TimeOff, UUID> {

    @Query("select t from TimeOff t where t.professionalId = :professionalId and t.startAt < :to and t.endAt > :from")
    List<TimeOff> findOverlapping(@Param("professionalId") UUID professionalId,
                                  @Param("from") Instant from, @Param("to") Instant to);
}
