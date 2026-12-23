package com.zjgsu.chr.appointment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "appointments", uniqueConstraints = @jakarta.persistence.UniqueConstraint(name = "uk_pet_appointment_time", columnNames = {"pet_id", "appointment_time"}))
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long petId;

    @Column(nullable = false)
    private LocalDateTime appointmentTime;

    @Column(nullable = false)
    private String reason;

    @Column(nullable = false)
    private String status;

    private String bookedBy;
    private String servingInstance;
    @Column(unique=true, length=64)
    private String requestHash;
    private String payloadHash;

    @com.fasterxml.jackson.annotation.JsonIgnore
    public String getBookedBy() { return bookedBy; }
    public String originalInstance() { return servingInstance; }
    public String fingerprint() { return payloadHash; }
    public void track(String user, String key, String fingerprint, String instance) {
        bookedBy = user;
        requestHash = key;
        payloadHash = fingerprint;
        servingInstance = instance;
    }

    protected Appointment() {
    }

    public Appointment(Long petId, LocalDateTime appointmentTime, String reason) {
        this.petId = petId;
        this.appointmentTime = appointmentTime;
        this.reason = reason;
        this.status = "SCHEDULED";
    }

    public void setStatus(String status) { this.status = status; }

    public Long getId() { return id; }
    public Long getPetId() { return petId; }
    public LocalDateTime getAppointmentTime() { return appointmentTime; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
}
