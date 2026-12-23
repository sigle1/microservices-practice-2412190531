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
    private jakarta.persistence.EntityManager db;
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
        return create(petId, appointmentTime, reason, null, null, null);
    }

    @Transactional
    public AppointmentCreated create(Long petId, LocalDateTime appointmentTime, String reason,
                                     String user, String key, String fingerprint) {
        if (!policy.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "预约服务暂时关闭");
        }
        // Cross-service validation happens before this service writes its own appointment data.
        PetServiceClient.PetSummary pet = petClient.requirePet(petId);
        if (appointmentRepository.existsByPetIdAndAppointmentTime(petId, appointmentTime)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "同一宠物不能在同一时段重复预约");
        }
        Appointment saved;
        Appointment booking = new Appointment(petId, appointmentTime, reason);
        booking.track(user, key, fingerprint, pet.instanceId());
        try { saved = appointmentRepository.saveAndFlush(booking); }
        catch (org.springframework.dao.DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "同一宠物不能在同一时段重复预约", ex);
        }
        enqueue(saved);
        return new AppointmentCreated(saved, pet.instanceId());
    }

    public java.util.List<Appointment> findAll() { return appointmentRepository.findAll(); }
    @Transactional
    public Appointment changeStatus(Long id, String status) {
        Appointment item = appointmentRepository.findLockedById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "预约不存在"));
        if (!"SCHEDULED".equals(item.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "只能处理已预约的记录");
        if (!java.util.Set.of("CANCELLED", "COMPLETED").contains(status)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "无效状态");
        item.setStatus(status);
        enqueue(item);
        return item;
    }

    private void enqueue(Appointment booking) {
        if (booking.getBookedBy() != null)
            db.persist(new com.zjgsu.chr.appointment.messaging.AppointmentEvent(booking));
    }
    public record AppointmentCreated(Appointment appointment, String petInstanceId) { }
}
