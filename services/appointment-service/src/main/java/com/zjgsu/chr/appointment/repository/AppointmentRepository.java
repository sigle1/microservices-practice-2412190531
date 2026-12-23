package com.zjgsu.chr.appointment.repository;

import com.zjgsu.chr.appointment.model.Appointment;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    java.util.Optional<Appointment> findByRequestHash(String hash);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.Optional<Appointment> findLockedById(Long id);
    boolean existsByPetIdAndAppointmentTime(Long petId, LocalDateTime appointmentTime);
}
