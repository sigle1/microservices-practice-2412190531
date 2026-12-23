package com.zjgsu.chr.appointment.messaging;

import com.zjgsu.chr.appointment.model.Appointment;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name="outbox_events", indexes=@Index(columnList="sent_at,next_attempt"))
public class AppointmentEvent {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(unique=true, nullable=false) String eventId;
    String recipient;
    Long appointmentId;
    Long petId;
    String appointmentTime;
    String status;
    int attempts;
    @Column(name="sent_at") LocalDateTime sentAt;
    @Column(name="next_attempt") LocalDateTime nextAttempt;

    protected AppointmentEvent() {}

    public AppointmentEvent(Appointment item) {
        eventId = UUID.randomUUID().toString();
        recipient = item.getBookedBy();
        appointmentId = item.getId();
        petId = item.getPetId();
        appointmentTime = item.getAppointmentTime().toString();
        status = item.getStatus();
        nextAttempt = LocalDateTime.now();
    }
}
