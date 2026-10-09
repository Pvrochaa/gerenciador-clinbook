package com.clinicbook.domain;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "services")
public class ServiceOffering {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "clinic_id", nullable = false)
    private UUID clinicId;

    @Column(nullable = false)
    private String name;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(nullable = false)
    private boolean active = true;

    protected ServiceOffering() {
    }

    public ServiceOffering(UUID clinicId, String name, int durationMinutes) {
        this.clinicId = clinicId;
        this.name = name;
        this.durationMinutes = durationMinutes;
    }

    public UUID getId() { return id; }
    public UUID getClinicId() { return clinicId; }
    public String getName() { return name; }
    public int getDurationMinutes() { return durationMinutes; }
    public boolean isActive() { return active; }
    public void setName(String name) { this.name = name; }
    public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }
    public void setActive(boolean active) { this.active = active; }
}
