package com.clinicbook.repository;

import com.clinicbook.domain.WorkingHour;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface WorkingHourRepository extends JpaRepository<WorkingHour, UUID> {

    List<WorkingHour> findByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(UUID professionalId);

    List<WorkingHour> findByProfessionalIdAndDayOfWeek(UUID professionalId, int dayOfWeek);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from WorkingHour w where w.professionalId = :professionalId")
    void deleteAllByProfessional(@Param("professionalId") UUID professionalId);
}
