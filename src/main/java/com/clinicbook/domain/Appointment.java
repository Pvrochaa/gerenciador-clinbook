package com.clinicbook.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "appointments")
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "clinic_id", nullable = false)
    private UUID clinicId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "professional_id")
    private Professional professional;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id")
    private ServiceOffering service;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id")
    private Client client;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AppointmentStatus status = AppointmentStatus.SCHEDULED;

    @Column(name = "cancel_token", nullable = false, unique = true)
    private String cancelToken;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Appointment() {
    }

    public Appointment(UUID clinicId, Professional professional, ServiceOffering service, Client client,
                       Instant startAt, Instant endAt, String cancelToken) {
        this.clinicId = clinicId;
        this.professional = professional;
        this.service = service;
        this.client = client;
        this.startAt = startAt;
        this.endAt = endAt;
        this.cancelToken = cancelToken;
    }

    public UUID getId() { return id; }
    public UUID getClinicId() { return clinicId; }
    public Professional getProfessional() { return professional; }
    public ServiceOffering getService() { return service; }
    public Client getClient() { return client; }
    public Instant getStartAt() { return startAt; }
    public Instant getEndAt() { return endAt; }
    public AppointmentStatus getStatus() { return status; }
    public String getCancelToken() { return cancelToken; }
    public void setStatus(AppointmentStatus status) { this.status = status; }
}
