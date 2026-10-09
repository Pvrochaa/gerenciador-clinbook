package com.clinicbook.domain;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "professionals")
public class Professional {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "clinic_id", nullable = false)
    private UUID clinicId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private boolean active = true;

    protected Professional() {
    }

    public Professional(UUID clinicId, String name) {
        this.clinicId = clinicId;
        this.name = name;
    }

    public UUID getId() { return id; }
    public UUID getClinicId() { return clinicId; }
    public String getName() { return name; }
    public boolean isActive() { return active; }
    public void setName(String name) { this.name = name; }
    public void setActive(boolean active) { this.active = active; }
}
