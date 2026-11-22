package com.zjgsu.chr.appointment.service;

import com.zjgsu.chr.appointment.client.PetClient;
import com.zjgsu.chr.appointment.client.PetServiceClient;
import com.zjgsu.chr.appointment.model.Appointment;
import com.zjgsu.chr.appointment.repository.AppointmentRepository;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final PetClient petClient;

    public AppointmentService(AppointmentRepository appointmentRepository, PetClient petClient) {
        this.appointmentRepository = appointmentRepository;
        this.petClient = petClient;
    }

    @Transactional
    public AppointmentCreated create(Long petId, LocalDateTime appointmentTime, String reason) {
        // Cross-service validation happens before this service writes its own appointment data.
        PetServiceClient.PetSummary pet = petClient.requirePet(petId);
        if (appointmentRepository.existsByPetIdAndAppointmentTime(petId, appointmentTime)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "同一宠物不能在同一时段重复预约");
        }
        Appointment saved = appointmentRepository.save(
                new Appointment(petId, appointmentTime, reason));
        return new AppointmentCreated(saved, pet.instanceId());
    }

    public record AppointmentCreated(Appointment appointment, String petInstanceId) { }
}
