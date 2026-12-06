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

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.context.ApplicationEventPublisher events;
    private final AppointmentRepository appointmentRepository;
    private final PetClient petClient;
    private final AppointmentPolicy policy;

    public AppointmentService(AppointmentRepository appointmentRepository, PetClient petClient, AppointmentPolicy policy) {
        this.appointmentRepository = appointmentRepository;
        this.petClient = petClient;
        this.policy = policy;
    }

    @Transactional
    public AppointmentCreated create(Long petId, LocalDateTime appointmentTime, String reason) {
        if (!policy.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "预约服务暂时关闭");
        }
        // Cross-service validation happens before this service writes its own appointment data.
        PetServiceClient.PetSummary pet = petClient.requirePet(petId);
        if (appointmentRepository.existsByPetIdAndAppointmentTime(petId, appointmentTime)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "同一宠物不能在同一时段重复预约");
        }
        Appointment saved = appointmentRepository.save(
                new Appointment(petId, appointmentTime, reason));
        events.publishEvent(new com.zjgsu.chr.appointment.messaging.AppointmentEvent(saved.getId(), petId, appointmentTime.toString()));
        return new AppointmentCreated(saved, pet.instanceId());
    }

    public record AppointmentCreated(Appointment appointment, String petInstanceId) { }
}
