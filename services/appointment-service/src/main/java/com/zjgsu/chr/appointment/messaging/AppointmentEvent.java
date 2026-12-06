package com.zjgsu.chr.appointment.messaging;
public record AppointmentEvent(Long appointmentId, Long petId, String appointmentTime) {}
