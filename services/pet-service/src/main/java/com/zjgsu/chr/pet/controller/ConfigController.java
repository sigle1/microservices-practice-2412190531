package com.zjgsu.chr.pet.controller;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RefreshScope
@RestController
public class ConfigController {
    @Value("${petcare.pet.notice:local-default}") private String notice;
    @Value("${CONFIG_ENV:dev}") private String environment;
    @GetMapping("/api/pets/config")
    public Map<String, String> config() { return Map.of("service", "pet-service", "environment", environment, "notice", notice); }
}
