package com.zjgsu.chr.appointment.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "pet-service")
public interface PetServiceClient {

    @GetMapping("/api/pets/{id}")
    PetSummary getPet(@PathVariable("id") Long id);

    record PetSummary(Long id, Long ownerId, String name, String species, String instanceId) { }
}
