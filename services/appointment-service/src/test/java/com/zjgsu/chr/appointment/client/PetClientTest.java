package com.zjgsu.chr.appointment.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import feign.FeignException;
import feign.Request;
import feign.Response;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class PetClientTest {

    private final PetServiceClient feignClient = org.mockito.Mockito.mock(PetServiceClient.class);
    private final PetClient petClient = new PetClient(feignClient);

    @Test
    void returnsPetAndServingInstanceFromFeignClient() {
        when(feignClient.getPet(1L)).thenReturn(
                new PetServiceClient.PetSummary(1L, 10L, "团团", "猫", "pet-a"));

        PetServiceClient.PetSummary pet = petClient.requirePet(1L);

        assertEquals("pet-a", pet.instanceId());
        verify(feignClient).getPet(1L);
    }

    @Test
    void missingPetReturns404() {
        Request request = Request.create(Request.HttpMethod.GET, "/api/pets/99",
                Map.of(), null, StandardCharsets.UTF_8, null);
        Response response = Response.builder()
                .status(404)
                .reason("Not Found")
                .request(request)
                .headers(Map.of())
                .build();
        when(feignClient.getPet(99L)).thenThrow(
                new FeignException.NotFound("not found", request, null, Map.of()));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> petClient.requirePet(99L));

        assertEquals(404, exception.getStatusCode().value());
    }

    @Test
    void unavailablePetServiceReturns503() {
        Request request = Request.create(Request.HttpMethod.GET, "/api/pets/1",
                Map.of(), null, StandardCharsets.UTF_8, null);
        Response response = Response.builder()
                .status(503)
                .reason("Service Unavailable")
                .request(request)
                .headers(Map.of())
                .build();
        when(feignClient.getPet(1L)).thenThrow(
                FeignException.errorStatus("PetServiceClient#getPet", response));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> petClient.requirePet(1L));

        assertEquals(503, exception.getStatusCode().value());
    }
}
