package com.zjgsu.chr.user;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "JWT_SECRET=test-only-secret-for-local-test-at-least-32-bytes")
class UserServiceApplicationTests {
    @Test
    void contextLoads() {
    }
}
