package com.clinicbook.repository;

import com.clinicbook.domain.Reminder;
import com.clinicbook.domain.ReminderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ReminderRepository extends JpaRepository<Reminder, UUID> {

    /** SKIP LOCKED permite várias instâncias da aplicação sem enviar o mesmo lembrete duas vezes. */
    @Query(value = """
            select * from reminders
            where status = 'PENDING' and send_at <= :now
            order by send_at
            limit :limit
            for update skip locked
            """, nativeQuery = true)
    List<Reminder> lockDue(@Param("now") Instant now, @Param("limit") int limit);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Reminder r set r.status = :to where r.appointment.id = :appointmentId and r.status = :from")
    int updateStatusByAppointment(@Param("appointmentId") UUID appointmentId,
                                  @Param("from") ReminderStatus from, @Param("to") ReminderStatus to);

    List<Reminder> findByAppointmentId(UUID appointmentId);
}
