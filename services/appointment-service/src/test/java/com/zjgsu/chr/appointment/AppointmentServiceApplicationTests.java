package com.zjgsu.chr.appointment;

import com.zjgsu.chr.appointment.client.PetServiceClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class AppointmentServiceApplicationTests {

    @MockitoBean
    PetServiceClient petServiceClient;

    @Test
    void contextLoads() {
    }
}
