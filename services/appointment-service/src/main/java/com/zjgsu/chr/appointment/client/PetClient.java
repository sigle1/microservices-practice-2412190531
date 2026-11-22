package com.zjgsu.chr.appointment.client;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class PetClient {

    private static final Logger log = LoggerFactory.getLogger(PetClient.class);

    private final PetServiceClient petServiceClient;

    public PetClient(PetServiceClient petServiceClient) {
        this.petServiceClient = petServiceClient;
    }

    public PetServiceClient.PetSummary requirePet(Long petId) {
        try {
            PetServiceClient.PetSummary pet = petServiceClient.getPet(petId);
            if (pet == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "宠物服务返回了空响应");
            }
            log.info("pet-service petId={} servedBy={}", petId, pet.instanceId());
            return pet;
        } catch (FeignException.NotFound exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "宠物不存在，不能创建预约: " + petId);
        } catch (FeignException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "宠物服务不可用，预约未创建: " + exception.getMessage(), exception);
        }
    }
}
