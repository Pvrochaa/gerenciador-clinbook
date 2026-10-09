package com.clinicbook.domain;

import jakarta.persistence.*;

import java.time.LocalTime;
import java.util.UUID;

/** Janela de trabalho em hora local da clínica. dayOfWeek segue ISO-8601 (1 = segunda ... 7 = domingo). */
@Entity
@Table(name = "working_hours")
public class WorkingHour {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "clinic_id", nullable = false)
    private UUID clinicId;

    @Column(name = "professional_id", nullable = false)
    private UUID professionalId;

    @Column(name = "day_of_week", nullable = false)
    private int dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    protected WorkingHour() {
    }

    public WorkingHour(UUID clinicId, UUID professionalId, int dayOfWeek, LocalTime startTime, LocalTime endTime) {
        this.clinicId = clinicId;
        this.professionalId = professionalId;
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public UUID getId() { return id; }
    public int getDayOfWeek() { return dayOfWeek; }
    public LocalTime getStartTime() { return startTime; }
    public LocalTime getEndTime() { return endTime; }
}
