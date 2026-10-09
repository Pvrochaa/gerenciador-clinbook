package com.clinicbook.domain;

import jakarta.persistence.*;

import java.util.UUID;

/** Dados mínimos do cliente: nome, e-mail e telefone. Nada de saúde. */
@Entity
@Table(name = "clients")
public class Client {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "clinic_id", nullable = false)
    private UUID clinicId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String email;

    private String phone;

    protected Client() {
    }

    public Client(UUID clinicId, String name, String email, String phone) {
        this.clinicId = clinicId;
        this.name = name;
        this.email = email;
        this.phone = phone;
    }

    public UUID getId() { return id; }
    public UUID getClinicId() { return clinicId; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public void setName(String name) { this.name = name; }
    public void setPhone(String phone) { this.phone = phone; }
}
