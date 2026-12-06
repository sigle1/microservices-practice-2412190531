package com.zjgsu.chr.pet.messaging;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
@Component
public class AppointmentConsumer {
    private static final Logger log = LoggerFactory.getLogger(AppointmentConsumer.class);
    @RabbitListener(queues = "petcare.appointment.notification")
    public void consume(String json) { log.info("APPOINTMENT_EVENT_CONSUMED notification={}", json); }
}
@Configuration
class AppointmentMessagingConfig {
    @Bean DirectExchange appointmentExchange() { return new DirectExchange("petcare.appointments", true, false); }
    @Bean Queue appointmentQueue() { return new Queue("petcare.appointment.notification", true); }
    @Bean Binding appointmentBinding(Queue appointmentQueue, DirectExchange appointmentExchange) {
        return BindingBuilder.bind(appointmentQueue).to(appointmentExchange).with("appointment.created");
    }
}
