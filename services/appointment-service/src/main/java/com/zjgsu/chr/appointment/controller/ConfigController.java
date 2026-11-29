package com.zjgsu.chr.appointment.controller;

import java.util.Map;
import com.zjgsu.chr.appointment.service.AppointmentPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RefreshScope
@RestController
public class ConfigController {
    @Value("${petcare.appointment.notice:local-default}") private String notice;
    @Value("${CONFIG_ENV:dev}") private String environment;
    @Value("${spring.cloud.openfeign.client.config.default.connectTimeout:0}") private int connectTimeout;
    @Value("${spring.cloud.openfeign.client.config.default.readTimeout:0}") private int readTimeout;
    private final AppointmentPolicy policy;
    public ConfigController(AppointmentPolicy policy) { this.policy = policy; }
    @GetMapping("/api/appointments/config")
    public Map<String, Object> config() { return Map.of("service", "appointment-service", "environment", environment, "notice", notice, "appointmentEnabled", policy.isEnabled(), "connectTimeoutMs", connectTimeout, "readTimeoutMs", readTimeout); }
}
