package com.zjgsu.chr.appointment.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;

@Component
@RefreshScope
public class AppointmentPolicy {
    @Value("${petcare.appointment.enabled:true}") private boolean enabled;
    public boolean isEnabled() { return enabled; }
}
