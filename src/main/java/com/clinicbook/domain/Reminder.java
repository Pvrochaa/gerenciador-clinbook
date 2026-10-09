package com.clinicbook.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reminders")
public class Reminder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "clinic_id", nullable = false)
    private UUID clinicId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id")
    private Appointment appointment;

    @Column(name = "send_at", nullable = false)
    private Instant sendAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReminderType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReminderStatus status = ReminderStatus.PENDING;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected Reminder() {
    }

    public Reminder(UUID clinicId, Appointment appointment, Instant sendAt, ReminderType type) {
        this.clinicId = clinicId;
        this.appointment = appointment;
        this.sendAt = sendAt;
        this.type = type;
    }

    public UUID getId() { return id; }
    public UUID getClinicId() { return clinicId; }
    public Appointment getAppointment() { return appointment; }
    public Instant getSendAt() { return sendAt; }
    public ReminderType getType() { return type; }
    public ReminderStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getSentAt() { return sentAt; }

    public void markSent(Instant now) {
        this.status = ReminderStatus.SENT;
        this.sentAt = now;
        this.attempts++;
    }

    public void markCancelled() {
        this.status = ReminderStatus.CANCELLED;
    }

    /** Registra falha; reagenda com backoff linear ou desiste ao atingir maxAttempts. */
    public void markFailed(Instant now, int maxAttempts) {
        this.attempts++;
        if (attempts >= maxAttempts) {
            this.status = ReminderStatus.FAILED;
        } else {
            this.sendAt = now.plusSeconds(300L * attempts);
        }
    }
}
