package com.zjgsu.chr.appointment.messaging;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;
@Component
public class AppointmentPublisher {
    private static final Logger log = LoggerFactory.getLogger(AppointmentPublisher.class);
    private final RabbitTemplate rabbit;
    public AppointmentPublisher(RabbitTemplate rabbit) { this.rabbit = rabbit; }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(AppointmentEvent event) {
        String json = "{\"appointmentId\":" + event.appointmentId() + ",\"petId\":" + event.petId() + ",\"appointmentTime\":\"" + event.appointmentTime() + "\"}";
        try { rabbit.convertAndSend("petcare.appointments", "appointment.created", json); log.info("APPOINTMENT_EVENT_SENT {}", json); }
        catch (Exception ex) { log.error("APPOINTMENT_EVENT_SEND_FAILED {}", json, ex); }
    }
}
