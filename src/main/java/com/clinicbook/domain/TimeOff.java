package com.clinicbook.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/** Folga ou bloqueio de um profissional. Considerado no cálculo de disponibilidade. */
@Entity
@Table(name = "time_off")
public class TimeOff {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "clinic_id", nullable = false)
    private UUID clinicId;

    @Column(name = "professional_id", nullable = false)
    private UUID professionalId;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    private String reason;

    protected TimeOff() {
    }

    public TimeOff(UUID clinicId, UUID professionalId, Instant startAt, Instant endAt, String reason) {
        this.clinicId = clinicId;
        this.professionalId = professionalId;
        this.startAt = startAt;
        this.endAt = endAt;
        this.reason = reason;
    }

    public UUID getId() { return id; }
    public UUID getProfessionalId() { return professionalId; }
    public String getReason() { return reason; }
    public Instant getStartAt() { return startAt; }
    public Instant getEndAt() { return endAt; }
}
