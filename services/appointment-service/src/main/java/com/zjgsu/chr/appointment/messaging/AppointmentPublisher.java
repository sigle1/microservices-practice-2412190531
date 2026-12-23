package com.zjgsu.chr.appointment.messaging;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

interface PendingEvents extends JpaRepository<AppointmentEvent, Long> {
    List<AppointmentEvent> findTop30BySentAtIsNullAndNextAttemptLessThanEqualOrderById(LocalDateTime now);
}

@Component
@EnableScheduling
public class AppointmentPublisher {
    private final PendingEvents events;
    private final RabbitTemplate rabbit;
    private final JsonMapper json = JsonMapper.builder().build();
    private static final org.slf4j.Logger log = LoggerFactory.getLogger(AppointmentPublisher.class);

    public AppointmentPublisher(PendingEvents events, RabbitTemplate rabbit) {
        this.events = events;
        this.rabbit = rabbit;
    }

    record Payload(Long appointmentId, Long petId, String appointmentTime,
                   String eventId, String recipient, String status) {}

    @Scheduled(fixedDelay=1500)
    public void deliver() {
        for (AppointmentEvent e : events.findTop30BySentAtIsNullAndNextAttemptLessThanEqualOrderById(LocalDateTime.now())) {
            CorrelationData confirm = new CorrelationData();
            e.attempts++;
            try {
                String body = json.writeValueAsString(new Payload(e.appointmentId, e.petId,
                    e.appointmentTime, e.eventId, e.recipient, e.status));
                rabbit.convertAndSend("petcare.inbox", "appointment.changed", body, confirm);
                if (!confirm.getFuture().get(5, TimeUnit.SECONDS).ack() || confirm.getReturned() != null)
                    throw new IllegalStateException("Publish rejected or unroutable");
                e.sentAt = LocalDateTime.now();
                log.info("APPOINTMENT_EVENT_SENT {}", body);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception failure) {
                e.nextAttempt = LocalDateTime.now().plusSeconds(1L << Math.min(e.attempts, 5));
                log.warn("APPOINTMENT_EVENT_RETRY event={} attempt={} cause={}",
                    e.eventId, e.attempts, failure.getClass().getSimpleName());
            }
            events.save(e);
        }
    }
}
