package com.zjgsu.chr.appointment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.zjgsu.chr.appointment.client.PetClient;
import com.zjgsu.chr.appointment.client.PetServiceClient;
import com.zjgsu.chr.appointment.repository.AppointmentRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class AppointmentServiceTest {

    @Autowired
    AppointmentService appointmentService;

    @Autowired
    AppointmentRepository appointmentRepository;

    @MockitoBean
    PetClient petClient;

    @BeforeEach
    void setUp() {
        appointmentRepository.deleteAll();
    }

    @Test
    void createsAppointmentThroughFeignAndKeepsServingInstance() {
        when(petClient.requirePet(7L)).thenReturn(
                new PetServiceClient.PetSummary(7L, 10L, "团团", "猫", "pet-b"));

        AppointmentService.AppointmentCreated created = appointmentService.create(
                7L, LocalDateTime.of(2027, 4, 1, 10, 0), "年度体检");

        assertEquals(7L, created.appointment().getPetId());
        assertEquals("pet-b", created.petInstanceId());
        assertEquals(1, appointmentRepository.count());
    }

    @Test
    void dependencyFailureReturns503WithoutSavingAppointment() {
        when(petClient.requirePet(7L)).thenThrow(
                new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "宠物服务不可用"));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> appointmentService.create(
                        7L, LocalDateTime.of(2027, 4, 1, 10, 0), "年度体检"));

        assertEquals(503, exception.getStatusCode().value());
        assertEquals(0, appointmentRepository.count());
    }
}
